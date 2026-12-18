/*
 * Ispirato a ERPNext (erpnext/buying/doctype/purchase_order/purchase_order.json,
 * purchase_order_item.json). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: consegna prevista e stato di evasione come nell'MVP "SGA"; IVA per riga.
 */
package it.appnegozi.shop.erp.buying;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Ordine a un fornitore. */
public record PurchaseOrder(
        String name,
        String supplier,
        String supplierName,
        LocalDate transactionDate,
        LocalDate scheduleDate,
        String setWarehouse,
        String supplierReference,
        String status,
        double totalQty,
        double netTotal,
        double totalTaxes,
        double grandTotal,
        double perReceived,
        double perBilled,
        String remarks,
        String owner,
        OffsetDateTime submittedOn,
        String submittedBy,
        OffsetDateTime closedOn,
        String closedBy,
        List<Item> items) {

    public static final String DRAFT = "Draft";
    public static final String TO_RECEIVE = "To Receive";
    public static final String COMPLETED = "Completed";
    public static final String CLOSED = "Closed";
    public static final String CANCELLED = "Cancelled";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    /** Confermato e con merce ancora da ricevere. */
    public boolean open() {
        return TO_RECEIVE.equals(status);
    }

    /** In ritardo: aperto e con una riga da ricevere la cui consegna prevista è passata. */
    public boolean lateOn(LocalDate today) {
        return open() && items.stream().anyMatch(i -> i.pendingQty() > 0 && i.scheduleDate().isBefore(today));
    }

    /** Riga. Quantità e prezzo nell'unità della riga; ricevuto al netto dei resi. */
    public record Item(UUID name, int idx, String itemCode, String itemName, String supplierPartNo, double qty,
                       String uom, String stockUom, double conversionFactor, double stockQty, double rate,
                       double discountPct, double amount, double vatRate, LocalDate scheduleDate, String warehouse,
                       double receivedQty, double billedAmt, String remarks) {

        @JsonProperty("pending_qty")
        public double pendingQty() {
            return Money.qty(Math.max(qty - receivedQty, 0));
        }

        /** Prezzo netto (sconto compreso) per unità della riga. */
        @JsonProperty("net_rate")
        public double netRate() {
            return Money.rate(rate * (1 - discountPct / 100));
        }
    }

    /** Il modulo. Le righe senza prezzo prendono quello proposto (fornitore, listino, ultimo acquisto). */
    public record Form(String supplier, LocalDate transactionDate, LocalDate scheduleDate, String setWarehouse,
                       String supplierReference, String remarks, List<Row> items) {
    }

    public record Row(String itemCode, String barcode, Double qty, String uom, Double rate, Double discountPct,
                      Double vatRate, LocalDate scheduleDate, String warehouse, String remarks) {
    }

    public record Summary(String name, String supplier, String supplierName, LocalDate transactionDate,
                          LocalDate scheduleDate, String setWarehouse, String status, double totalQty,
                          double netTotal, double grandTotal, double perReceived, double perBilled, boolean late,
                          int items) {
    }
}
