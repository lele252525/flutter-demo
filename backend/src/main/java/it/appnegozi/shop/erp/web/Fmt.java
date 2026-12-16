package it.appnegozi.shop.erp.web;

import org.springframework.stereotype.Component;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formattazione all'italiana per le pagine: nei template si usa come
 * {@code ${@fmt.money(x)}}. I nomi interni di ERPNext (Material Receipt,
 * docstatus 1, ...) diventano parole da negozio.
 */
@Component("fmt")
public class Fmt {

    private static final DecimalFormatSymbols IT = DecimalFormatSymbols.getInstance(Locale.ITALY);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public String qty(double value) {
        return new DecimalFormat("#,##0.###", IT).format(value);
    }

    public String money(double value) {
        return new DecimalFormat("#,##0.00", IT).format(value) + " €";
    }

    /** Costo unitario: 2 decimali, fino a 4 se servono. */
    public String rate(double value) {
        return new DecimalFormat("#,##0.00##", IT).format(value) + " €";
    }

    /** Numero da rimettere in un campo di modulo (punto decimale, niente migliaia). */
    public String input(Double value) {
        if (value == null) return "";
        return value == Math.rint(value) ? String.valueOf(value.longValue()) : String.valueOf(value);
    }

    public String date(LocalDate date) {
        return date == null ? "" : date.format(DATE);
    }

    public String time(LocalTime time) {
        return time == null ? "" : time.format(TIME);
    }

    public String purpose(String purpose) {
        return switch (purpose == null ? "" : purpose) {
            case "Material Receipt" -> "Carico";
            case "Material Issue" -> "Scarico";
            case "Material Transfer" -> "Trasferimento";
            case "Stock Reconciliation" -> "Inventario";
            case "Opening Stock" -> "Giacenza iniziale";
            default -> purpose;
        };
    }

    public String status(int docstatus) {
        return switch (docstatus) {
            case 0 -> "Bozza";
            case 1 -> "Confermato";
            default -> "Annullato";
        };
    }

    public String statusClass(int docstatus) {
        return switch (docstatus) {
            case 0 -> "badge";
            case 1 -> "badge badge-ok";
            default -> "badge badge-off";
        };
    }

    public String voucher(String voucherType) {
        return "Stock Reconciliation".equals(voucherType) ? "Inventario" : "Movimento";
    }

    public String method(String method) {
        if (method == null || method.isBlank()) return "Come da impostazioni";
        return switch (method) {
            case "FIFO" -> "FIFO — esce prima la merce entrata prima";
            case "LIFO" -> "LIFO — esce prima la merce entrata per ultima";
            case "Moving Average" -> "Costo medio ponderato";
            default -> method;
        };
    }

    /** Numeri di serie (o altro testo) uno per riga → elenco. */
    public java.util.List<String> lines(String text) {
        if (text == null || text.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(text.split("[\\s,;]+")).filter(t -> !t.isBlank()).toList();
    }

    /** Valori di un attributo per il modulo: "Nero = NER", uno per riga. */
    public String attributeValues(it.appnegozi.shop.erp.stock.variant.ItemAttributeService.ItemAttribute a) {
        return String.join("\n", a.valuesOrEmpty().stream()
                .map(v -> v.attributeValue() + " = " + v.abbr()).toList());
    }

    /** "Nero, Bianco, Blu". */
    public String attributeSummary(it.appnegozi.shop.erp.stock.variant.ItemAttributeService.ItemAttribute a) {
        return String.join(", ", a.valuesOrEmpty().stream()
                .map(it.appnegozi.shop.erp.stock.variant.ItemAttributeService.Value::attributeValue).toList());
    }

    /** Stato del numero di serie. */
    public String serialStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Active" -> "In magazzino";
            case "Delivered" -> "Consegnato";
            case "Expired" -> "Garanzia scaduta";
            default -> "Uscito";
        };
    }

    /** Tipo di riordino. */
    public String reorderType(String type) {
        return switch (type == null ? "" : type) {
            case "Transfer" -> "Trasferimento";
            case "Manufacture" -> "Produzione";
            default -> "Acquisto";
        };
    }

    /** "fra 12 giorni", "oggi", "scaduto da 3 giorni". */
    public String expiry(Integer days) {
        if (days == null) return "";
        if (days == 0) return "scade oggi";
        if (days == 1) return "scade domani";
        if (days > 0) return "fra " + days + " giorni";
        return days == -1 ? "scaduto ieri" : "scaduto da " + (-days) + " giorni";
    }

    /** Classe del badge della scadenza: scaduto, in scadenza, lontano. */
    public String expiryClass(Integer days, int warningDays) {
        if (days == null) return "badge";
        if (days < 0) return "badge badge-off";
        return days <= warningDays ? "badge badge-warn" : "badge badge-ok";
    }

    /** Segno esplicito per le quantità del registro: +3, −2. */
    public String signedQty(double value) {
        return (value > 0 ? "+" : value < 0 ? "−" : "") + qty(Math.abs(value));
    }
}
