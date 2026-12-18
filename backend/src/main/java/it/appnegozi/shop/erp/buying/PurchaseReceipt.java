/*
 * Ispirato a ERPNext (erpnext/stock/doctype/purchase_receipt/purchase_receipt.json,
 * purchase_receipt_item.json; resi con is_return e return_against).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: il movimento di magazzino è un carico (o scarico per i resi) collegato, come
 * nell'MVP "SGA" (ricevimento con il DDT del fornitore che carica il magazzino ed evade l'ordine).
 */
package it.appnegozi.shop.erp.buying;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Ricevimento merce dal fornitore, oppure reso al fornitore ({@code isReturn}). */
public record PurchaseReceipt(
        String name,
        String supplier,
        String supplierName,
        LocalDate postingDate,
        String setWarehouse,
        String supplierDeliveryNote,
        boolean isReturn,
        String returnAgainst,
        String status,
        double totalQty,
        double netTotal,
        double perBilled,
        String stockEntry,
        String remarks,
        String owner,
        OffsetDateTime submittedOn,
        String submittedBy,
        List<Item> items) {

    public static final String DRAFT = "Draft";
    public static final String COMPLETED = "Completed";
    public static final String CANCELLED = "Cancelled";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    /** Riga. {@code rate}: prezzo netto per unità della riga. */
    public record Item(UUID name, int idx, String itemCode, String itemName, double qty, String uom, String stockUom,
                       double conversionFactor, double stockQty, double rate, double amount, double vatRate,
                       String warehouse, String purchaseOrder, UUID purchaseOrderItem, UUID returnOf,
                       double returnedQty, double billedAmt, String batchNo, LocalDate expiryDate, String serialNo,
                       String remarks) {
    }

    /** Il modulo. Una riga con {@code purchaseOrderItem} evade quella riga d'ordine. */
    public record Form(String supplier, LocalDate postingDate, String setWarehouse, String supplierDeliveryNote,
                       String remarks, List<Row> items) {
    }

    public record Row(String itemCode, String barcode, Double qty, String uom, Double rate, Double vatRate,
                      String warehouse, UUID purchaseOrderItem, String batchNo, LocalDate expiryDate, String serialNo,
                      String remarks) {
    }

    /** Reso: quali righe del ricevimento tornano al fornitore e quanto (nell'unità della riga). */
    public record ReturnForm(LocalDate postingDate, String remarks, List<ReturnRow> items) {
    }

    public record ReturnRow(UUID receiptItem, Double qty, String serialNo) {
    }

    public record Summary(String name, String supplier, String supplierName, LocalDate postingDate,
                          String supplierDeliveryNote, boolean isReturn, String returnAgainst, String status,
                          double totalQty, double netTotal, double perBilled, String orders) {
    }
}
