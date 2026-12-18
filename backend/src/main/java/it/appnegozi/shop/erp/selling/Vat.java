/*
 * Calcoli della fattura secondo le regole FatturaPA, ripresi dall'MVP "SGA" (CalcoloFattura):
 * importo di riga = quantità × prezzo × (1 − sconto), arrotondato a 2 decimali; riepilogo per
 * coppia (aliquota, natura): imposta = imponibile × aliquota; totale = imponibili + imposte.
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.buying.PurchaseInvoice;
import it.appnegozi.shop.erp.core.ValidationError;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Castelletto IVA e regole delle nature. */
public final class Vat {

    /** Riga del castelletto. */
    public record Line(double vatRate, String vatNature, double taxable, double tax) {
    }

    /** Una riga di documento vista dal castelletto. */
    public record Amount(double vatRate, String vatNature, double amount) {
    }

    /** Nature soggette all'imposta di bollo (operazioni senza IVA sopra 77,47 €). */
    private static final Set<String> STAMP_NATURES = Set.of("N1", "N2.1", "N2.2", "N3.5", "N3.6", "N4");
    public static final double STAMP_THRESHOLD = 77.47;
    public static final double STAMP_AMOUNT = 2.00;

    private Vat() {
    }

    public static double amount(double qty, double rate, double discountPct) {
        return Money.eur(qty * rate * (1 - discountPct / 100));
    }

    public static List<Line> summary(List<Amount> rows) {
        Map<String, double[]> by = new LinkedHashMap<>();
        Map<String, Amount> keys = new LinkedHashMap<>();
        for (Amount r : rows) {
            String key = r.vatRate() + "|" + (r.vatNature() == null ? "" : r.vatNature());
            by.computeIfAbsent(key, k -> new double[1])[0] += r.amount();
            keys.putIfAbsent(key, r);
        }
        List<Line> out = new ArrayList<>();
        for (var e : by.entrySet()) {
            Amount k = keys.get(e.getKey());
            double taxable = Money.eur(e.getValue()[0]);
            out.add(new Line(k.vatRate(), k.vatNature(), taxable, Money.vat(taxable, k.vatRate())));
        }
        out.sort(Comparator.comparingDouble(Line::vatRate).reversed()
                .thenComparing(l -> l.vatNature() == null ? "" : l.vatNature()));
        return out;
    }

    public static double taxes(List<Amount> rows) {
        return Money.eur(summary(rows).stream().mapToDouble(Line::tax).sum());
    }

    /** Bollo virtuale: 2 € se le operazioni senza IVA soggette a bollo superano 77,47 €. */
    public static double stampDuty(List<Line> summary) {
        double exempt = summary.stream().filter(l -> l.vatNature() != null && STAMP_NATURES.contains(l.vatNature()))
                .mapToDouble(Line::taxable).sum();
        return exempt > STAMP_THRESHOLD ? STAMP_AMOUNT : 0;
    }

    /** Aliquota e natura di una riga: con aliquota 0 serve la natura, altrimenti la natura non c'è. */
    public static String nature(String where, double vatRate, String nature) {
        if (vatRate < 0 || vatRate >= 100) {
            throw new ValidationError(where + "l'aliquota IVA va da 0 a 99 %");
        }
        String n = nature == null || nature.isBlank() ? null : nature.strip().toUpperCase(java.util.Locale.ROOT);
        if (vatRate == 0) {
            if (n == null) {
                throw new ValidationError(where + "per le righe con aliquota 0 % indica la natura IVA");
            }
            if (PurchaseInvoice.VAT_NATURES.stream().noneMatch(x -> x[0].equals(n))) {
                throw new ValidationError(where + "natura IVA non valida: " + n);
            }
            return n;
        }
        return null;
    }

    /** Riferimento normativo stampato nella fattura elettronica per le righe senza IVA. */
    public static String legalReference(String nature) {
        return switch (nature) {
            case "N1" -> "Escluse ex art. 15 DPR 633/72";
            case "N2.1" -> "Non soggette ad IVA ai sensi degli artt. da 7 a 7-septies DPR 633/72";
            case "N2.2" -> "Non soggette - altri casi";
            case "N3.1" -> "Non imponibili - esportazioni art. 8 DPR 633/72";
            case "N3.2" -> "Non imponibili - cessioni intracomunitarie art. 41 DL 331/93";
            case "N3.5" -> "Non imponibili - a seguito di dichiarazioni d'intento";
            case "N3.6" -> "Non imponibili - altre operazioni";
            case "N4" -> "Esenti art. 10 DPR 633/72";
            case "N5" -> "Regime del margine art. 36 DL 41/95";
            case "N6.1" -> "Inversione contabile art. 17 DPR 633/72";
            case "N7" -> "IVA assolta in altro stato UE";
            default -> nature;
        };
    }
}
