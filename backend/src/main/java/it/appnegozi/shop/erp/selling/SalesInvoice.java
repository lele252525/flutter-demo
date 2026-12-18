/*
 * Ispirato a ERPNext (erpnext/accounts/doctype/sales_invoice/sales_invoice.json,
 * sales_invoice_item.json, payment_entry.json). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: tipi documento della fattura elettronica (TD01, TD24, TD04), bollo virtuale,
 * numerazione all'emissione e stato di invio allo SDI come nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.selling;

import com.fasterxml.jackson.annotation.JsonProperty;
import it.appnegozi.shop.erp.buying.Money;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Fattura a un cliente (immediata, differita, accompagnatoria) o nota di credito. */
public record SalesInvoice(String name, String customer, String customerName, String documentType,
                           LocalDate postingDate, LocalDate dueDate, String paymentMode, boolean updateStock,
                           String setWarehouse, String returnAgainst, String customerPo, String status,
                           double netTotal, double totalTaxes, double grandTotal, double stampDuty,
                           double outstandingAmount, double paidAmount, double totalCost, String stockEntry,
                           String sdiFileName, OffsetDateTime sdiSentOn, String remarks, String owner,
                           List<Item> items, List<Vat.Line> vatSummary, List<Payment> payments) {

    public static final String DRAFT = "Draft";
    public static final String SUBMITTED = "Submitted";
    public static final String CANCELLED = "Cancelled";

    public static final String TD01 = "TD01";
    public static final String TD24 = "TD24";
    public static final String TD04 = "TD04";

    public static final String DRAFT_PREFIX = "BOZZA-FT-";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    public boolean submitted() {
        return SUBMITTED.equals(status);
    }

    public boolean creditNote() {
        return TD04.equals(documentType);
    }

    @JsonProperty("numbered")
    public boolean numbered() {
        return !name.startsWith(DRAFT_PREFIX);
    }

    @JsonProperty("margin")
    public double margin() {
        return Money.eur((creditNote() ? -1 : 1) * (netTotal - totalCost));
    }

    /** Stato dell'incasso: unpaid, partly_paid, paid, overdue, credit (da rimborsare), oppure null. */
    public String paymentStatus(LocalDate today) {
        if (!submitted() || creditNote()) return null;
        if (outstandingAmount < -0.005) return "credit";
        if (outstandingAmount <= 0.005) return "paid";
        if (dueDate.isBefore(today)) return "overdue";
        return outstandingAmount < grandTotal - 0.005 ? "partly_paid" : "unpaid";
    }

    /** "Fattura", "Fattura differita", "Nota di credito". */
    @JsonProperty("document_label")
    public String documentLabel() {
        return label(documentType);
    }

    public static String label(String documentType) {
        return switch (documentType) {
            case TD24 -> "Fattura differita";
            case TD04 -> "Nota di credito";
            default -> "Fattura";
        };
    }

    public record Item(UUID name, int idx, String itemCode, String description, double qty, String uom,
                       String stockUom, double conversionFactor, double stockQty, double rate, double discountPct,
                       double amount, double vatRate, String vatNature, String warehouse, String salesOrder,
                       UUID soDetail, String deliveryNote, UUID dnDetail, LocalDate ddtDate, UUID returnOf,
                       String batchNo, String batchDetail, String serialNo, double incomingRate) {
    }

    public record Payment(String name, LocalDate paymentDate, double amount, String modeOfPayment, String reference,
                          String remarks) {
    }

    /** Modulo di una fattura immediata (o di una bozza già preparata, da correggere). */
    public record Form(String customer, LocalDate postingDate, LocalDate dueDate, String paymentMode,
                       Boolean updateStock, String setWarehouse, String customerPo, String remarks, List<Row> items) {
    }

    /**
     * Riga. Con {@code soDetail}, {@code dnDetail} o {@code returnOf} articolo, unità e prezzo
     * vengono dall'ordine, dal DDT o dalla fattura rettificata; senza articolo è una riga
     * descrittiva (servizio, spese).
     */
    public record Row(String itemCode, String barcode, String description, Double qty, String uom, Double rate,
                      Double discountPct, Double vatRate, String vatNature, UUID soDetail, UUID dnDetail,
                      UUID returnOf, String batchNo, String serialNo) {
    }

    public record PaymentForm(LocalDate paymentDate, Double amount, String modeOfPayment, String reference,
                              String remarks) {
    }

    public record Summary(String name, String customer, String customerName, String documentType,
                          LocalDate postingDate, LocalDate dueDate, String status, double grandTotal,
                          double outstandingAmount, boolean overdue, boolean sent, String deliveryNotes) {

        /** Come {@link SalesInvoice#paymentStatus}: la scadenza passata è già in {@code overdue}. */
        @JsonProperty("payment_status")
        public String paymentStatus() {
            if (!SUBMITTED.equals(status) || TD04.equals(documentType)) return null;
            if (outstandingAmount < -0.005) return "credit";
            if (outstandingAmount <= 0.005) return "paid";
            if (overdue) return "overdue";
            return outstandingAmount < grandTotal - 0.005 ? "partly_paid" : "unpaid";
        }
    }
}
