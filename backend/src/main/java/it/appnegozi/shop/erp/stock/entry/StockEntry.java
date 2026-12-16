/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_entry/stock_entry.json,
 * stock_entry_detail/stock_entry_detail.json). Copyright (c) Frappe Technologies Pvt. Ltd.
 * and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: record Java con i soli campi di carico, scarico e trasferimento; lotto,
 * scadenza del lotto nuovo e numeri di serie sulla riga come in ERPNext v14.
 */
package it.appnegozi.shop.erp.stock.entry;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Movimento di magazzino confermato, in bozza o annullato. */
public record StockEntry(
        String name,
        String stockEntryType,
        String purpose,
        LocalDate postingDate,
        LocalTime postingTime,
        boolean setPostingTime,
        String fromWarehouse,
        String toWarehouse,
        String remarks,
        double totalIncomingValue,
        double totalOutgoingValue,
        double valueDifference,
        double totalAmount,
        int docstatus,
        String owner,
        List<Detail> items) {

    /** Carico: entra merce (acquisto senza fattura, omaggi, ritrovamenti). */
    public static final String MATERIAL_RECEIPT = "Material Receipt";
    /** Scarico: esce merce (rotture, uso interno, furti, campioni). */
    public static final String MATERIAL_ISSUE = "Material Issue";
    /** Trasferimento tra due magazzini del negozio. */
    public static final String MATERIAL_TRANSFER = "Material Transfer";

    /**
     * Produzione: i componenti escono, il prodotto finito entra al valore dei componenti più
     * le lavorazioni. Lo crea solo l'ordine di produzione.
     */
    public static final String MANUFACTURE = "Manufacture";

    public static final List<String> PURPOSES = List.of(MATERIAL_RECEIPT, MATERIAL_ISSUE, MATERIAL_TRANSFER, MANUFACTURE);

    /** Riga (Stock Entry Detail). I costi sono per unità di magazzino, come in ERPNext. */
    public record Detail(
            UUID name,
            int idx,
            String itemCode,
            String itemName,
            String sWarehouse,
            String tWarehouse,
            double qty,
            String uom,
            String stockUom,
            double conversionFactor,
            double transferQty,
            double basicRate,
            double basicAmount,
            double valuationRate,
            double amount,
            boolean allowZeroValuationRate,
            String barcode,
            String batchNo,
            LocalDate expiryDate,
            /** numeri di serie, uno per riga */
            String serialNo) {

        public Detail withTracking(String batch, String serials) {
            return new Detail(name, idx, itemCode, itemName, sWarehouse, tWarehouse, qty, uom, stockUom,
                    conversionFactor, transferQty, basicRate, basicAmount, valuationRate, amount,
                    allowZeroValuationRate, barcode, batch, expiryDate, serials);
        }
    }

    /** Il modulo che arriva dall'app o dal web. */
    public record Form(
            String purpose,
            boolean setPostingTime,
            LocalDate postingDate,
            LocalTime postingTime,
            String fromWarehouse,
            String toWarehouse,
            String remarks,
            List<Row> items) {
    }

    /** Riga del modulo: l'articolo si può indicare anche con il codice a barre. */
    public record Row(
            String itemCode,
            String barcode,
            String sWarehouse,
            String tWarehouse,
            Double qty,
            String uom,
            Double basicRate,
            Boolean allowZeroValuationRate,
            String batchNo,
            LocalDate expiryDate,
            String serialNo) {

        /** Riga senza lotto e numeri di serie. */
        public Row(String itemCode, String barcode, String sWarehouse, String tWarehouse, Double qty, String uom,
                   Double basicRate, Boolean allowZeroValuationRate) {
            this(itemCode, barcode, sWarehouse, tWarehouse, qty, uom, basicRate, allowZeroValuationRate, null, null, null);
        }
    }
}
