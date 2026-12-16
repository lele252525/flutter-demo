/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_reconciliation/stock_reconciliation.json,
 * stock_reconciliation_item/stock_reconciliation_item.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: record Java; lotto e seriali sulla riga (ERPNext v14).
 */
package it.appnegozi.shop.erp.stock.reconciliation;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Inventario: la merce contata diventa la giacenza (e il costo indicato il nuovo costo). */
public record StockReconciliation(
        String name,
        String purpose,
        LocalDate postingDate,
        LocalTime postingTime,
        boolean setPostingTime,
        String setWarehouse,
        double differenceAmount,
        String remarks,
        int docstatus,
        String owner,
        List<Detail> items) {

    public static final String STOCK_RECONCILIATION = "Stock Reconciliation";
    /** Giacenza iniziale: si usa all'avvio del gestionale, quando l'articolo non ha ancora movimenti. */
    public static final String OPENING_STOCK = "Opening Stock";

    /** Riga. {@code qty} o {@code valuationRate} null = "resta com'è". */
    public record Detail(
            UUID name,
            int idx,
            String itemCode,
            String itemName,
            String warehouse,
            Double qty,
            Double valuationRate,
            double amount,
            double currentQty,
            double currentValuationRate,
            double currentAmount,
            double quantityDifference,
            double amountDifference,
            String batchNo,
            LocalDate expiryDate,
            /** numeri di serie contati, uno per riga */
            String serialNo,
            /** numeri di serie che risultavano prima dell'inventario */
            String currentSerialNo) {

        public Detail withBatch(String batch) {
            return new Detail(name, idx, itemCode, itemName, warehouse, qty, valuationRate, amount, currentQty,
                    currentValuationRate, currentAmount, quantityDifference, amountDifference, batch, expiryDate,
                    serialNo, currentSerialNo);
        }
    }

    public record Form(
            String purpose,
            boolean setPostingTime,
            LocalDate postingDate,
            LocalTime postingTime,
            String setWarehouse,
            String remarks,
            List<Row> items) {
    }

    public record Row(String itemCode, String barcode, String warehouse, Double qty, Double valuationRate,
                      String batchNo, LocalDate expiryDate, String serialNo) {

        /** Riga senza lotto e numeri di serie. */
        public Row(String itemCode, String barcode, String warehouse, Double qty, Double valuationRate) {
            this(itemCode, barcode, warehouse, qty, valuationRate, null, null, null);
        }
    }
}
