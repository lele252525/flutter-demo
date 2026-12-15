/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_reconciliation/stock_reconciliation.json,
 * stock_reconciliation_item/stock_reconciliation_item.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: record Java senza lotti e seriali.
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
            double amountDifference) {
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

    public record Row(String itemCode, String barcode, String warehouse, Double qty, Double valuationRate) {
    }
}
