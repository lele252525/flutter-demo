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

    // ---------- produzione ----------

    public String bomStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "Released" -> "Rilasciata";
            case "Obsolete" -> "Obsoleta";
            default -> status;
        };
    }

    public String bomStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Released" -> "badge badge-ok";
            case "Obsolete" -> "badge badge-off";
            default -> "badge badge-warn";
        };
    }

    public String woStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "Completed" -> "Prodotto";
            case "Reversed" -> "Stornato";
            default -> status;
        };
    }

    public String woStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Completed" -> "badge badge-ok";
            case "Reversed" -> "badge badge-off";
            default -> "badge badge-warn";
        };
    }

    /** Vista della riga di distinta. */
    public String bomView(String view) {
        return switch (view == null ? "" : view) {
            case "Technical" -> "Tecnica";
            case "Production" -> "Produzione";
            default -> "Tutte";
        };
    }

    /** Minuti leggibili: 45 min, 2 h 10 min. */
    public String minutes(double minutes) {
        if (minutes < 60) return qty(minutes) + " min";
        long h = (long) (minutes / 60);
        double rest = minutes - h * 60;
        return h + " h" + (rest >= 0.05 ? " " + qty(Math.round(rest * 10) / 10.0) + " min" : "");
    }

    /** Azione del piano fabbisogni. */
    public String planAction(String action) {
        return switch (action == null ? "" : action) {
            case "PRODURRE" -> "Da produrre";
            case "ACQUISTARE" -> "Da acquistare";
            case "FANTASMA" -> "Fantasma";
            case "PIANIFICAZIONE" -> "Codice fittizio";
            default -> action;
        };
    }

    public String costBasis(String basis) {
        return switch (basis == null ? "" : basis) {
            case "Last Purchase Rate" -> "Ultimo costo d'acquisto";
            case "Item Cost" -> "Costo indicato nell'articolo";
            default -> "Costo medio di magazzino (valorizzazione)";
        };
    }

    /** Rientro dei livelli nelle tabelle ad albero: tre spazi per livello. */
    public String indent(int level) {
        return "\u00a0\u00a0\u00a0".repeat(Math.max(0, level));
    }

    // ---------- acquisti ----------

    /** Stato dell'ordine al fornitore. */
    public String poStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "To Receive" -> "Da ricevere";
            case "Completed" -> "Ricevuto";
            case "Closed" -> "Chiuso";
            case "Cancelled" -> "Annullato";
            default -> status;
        };
    }

    public String poStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Completed", "Closed" -> "badge badge-ok";
            case "Cancelled" -> "badge badge-off";
            case "To Receive" -> "badge";
            default -> "badge badge-warn";
        };
    }

    /** Stato del ricevimento (o del reso). */
    public String prStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "Completed" -> "Confermato";
            case "Cancelled" -> "Annullato";
            default -> status;
        };
    }

    public String prStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Completed" -> "badge badge-ok";
            case "Cancelled" -> "badge badge-off";
            default -> "badge badge-warn";
        };
    }

    /** Stato della fattura, contando i pagamenti. */
    public String piStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "Unpaid" -> "Da pagare";
            case "Partly Paid" -> "Pagata in parte";
            case "Paid" -> "Pagata";
            case "Overdue" -> "Scaduta";
            case "Submitted" -> "Registrata";
            case "Cancelled" -> "Annullata";
            default -> status;
        };
    }

    public String piStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Paid" -> "badge badge-ok";
            case "Overdue", "Cancelled" -> "badge badge-off";
            case "Unpaid", "Partly Paid" -> "badge";
            default -> "badge badge-warn";
        };
    }

    /** Fascia dello scadenzario. */
    public String bucket(String bucket) {
        return switch (bucket == null ? "" : bucket) {
            case "overdue" -> "Scaduta";
            case "week" -> "Entro 7 giorni";
            case "month" -> "Entro 30 giorni";
            default -> "Più avanti";
        };
    }

    /** "fra 5 giorni", "oggi", "da 3 giorni". */
    public String daysFrom(long days) {
        if (days == 0) return "oggi";
        if (days == 1) return "domani";
        if (days == -1) return "da ieri";
        return days > 0 ? "fra " + days + " giorni" : "da " + (-days) + " giorni";
    }

    /** Percentuale senza decimali inutili: 50 %, 33,3 %. */
    public String pct(double value) {
        return qty(Math.round(value * 10) / 10.0) + " %";
    }

    // ---------- vendite ----------

    /** Stato dell'offerta (con "scaduta" calcolata). */
    public String qtnStatus(String status, boolean expired) {
        if (expired) return "Scaduta";
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "Open" -> "Inviata";
            case "Ordered" -> "Accettata";
            case "Lost" -> "Rifiutata";
            default -> status;
        };
    }

    public String qtnStatusClass(String status, boolean expired) {
        if (expired) return "badge badge-off";
        return switch (status == null ? "" : status) {
            case "Ordered" -> "badge badge-ok";
            case "Lost" -> "badge badge-off";
            case "Open" -> "badge";
            default -> "badge badge-warn";
        };
    }

    /** Stato dell'ordine del cliente. */
    public String soStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "To Deliver and Bill" -> "Da consegnare";
            case "To Deliver" -> "Da consegnare (fatturato)";
            case "To Bill" -> "Da fatturare";
            case "Completed" -> "Evaso";
            case "Closed" -> "Chiuso";
            case "Cancelled" -> "Annullato";
            default -> status;
        };
    }

    public String soStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Completed", "Closed" -> "badge badge-ok";
            case "Cancelled" -> "badge badge-off";
            case "Draft" -> "badge badge-warn";
            default -> "badge";
        };
    }

    /** Stato del DDT. */
    public String dnStatus(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "Bozza";
            case "To Bill" -> "Da fatturare";
            case "Completed" -> "Chiuso";
            case "Cancelled" -> "Annullato";
            default -> status;
        };
    }

    public String dnStatusClass(String status) {
        return switch (status == null ? "" : status) {
            case "Completed" -> "badge badge-ok";
            case "Cancelled" -> "badge badge-off";
            case "To Bill" -> "badge";
            default -> "badge badge-warn";
        };
    }

    /** Stato della fattura al cliente: bozza, annullata, oppure lo stato dell'incasso. */
    public String siStatus(String status, String paymentStatus) {
        if (!"Submitted".equals(status)) return "Draft".equals(status) ? "Bozza" : "Annullata";
        return switch (paymentStatus == null ? "" : paymentStatus) {
            case "unpaid" -> "Da incassare";
            case "partly_paid" -> "Incassata in parte";
            case "paid" -> "Incassata";
            case "overdue" -> "Scaduta";
            case "credit" -> "Da rimborsare";
            default -> "Emessa";
        };
    }

    public String siStatusClass(String status, String paymentStatus) {
        if ("Cancelled".equals(status)) return "badge badge-off";
        if (!"Submitted".equals(status)) return "badge badge-warn";
        return switch (paymentStatus == null ? "" : paymentStatus) {
            case "paid" -> "badge badge-ok";
            case "overdue", "credit" -> "badge badge-off";
            default -> "badge";
        };
    }

    /** TD01, TD24, TD04. */
    public String docType(String type) {
        return it.appnegozi.shop.erp.selling.SalesInvoice.label(type == null ? "" : type);
    }

    /** MP05 → "Bonifico". */
    public String paymentMode(String code) {
        return it.appnegozi.shop.erp.selling.Customer.PAYMENT_MODES.getOrDefault(code, code);
    }

    /** "B-1=5;A-2=1" → "B-1 (5), A-2 (1)". */
    public String batches(String detail) {
        if (detail == null || detail.isBlank()) return "";
        StringBuilder b = new StringBuilder();
        it.appnegozi.shop.erp.selling.SalesStock.parseBatches(detail).forEach((k, v) ->
                b.append(b.isEmpty() ? "" : ", ").append(k).append(" (").append(qty(v)).append(')'));
        return b.toString();
    }
}
