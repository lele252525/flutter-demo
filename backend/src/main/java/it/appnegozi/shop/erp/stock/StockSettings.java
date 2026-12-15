/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_settings, erpnext/stock/utils.py:
 * get_valuation_method). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java; un solo
 * parametro per il metodo di valorizzazione (niente Company).
 */
package it.appnegozi.shop.erp.stock;

/** Impostazioni di magazzino del negozio (documento "Single" Stock Settings). */
public record StockSettings(
        String itemGroup,
        String stockUom,
        String defaultWarehouse,
        String valuationMethod,
        boolean allowNegativeStock) {

    public static final String FIFO = "FIFO";
    public static final String MOVING_AVERAGE = "Moving Average";
    public static final String LIFO = "LIFO";

    /** {@code get_valuation_method}: quello dell'articolo, altrimenti quello del negozio. */
    public String valuationMethodFor(String itemValuationMethod) {
        return itemValuationMethod != null && !itemValuationMethod.isBlank() ? itemValuationMethod : valuationMethod;
    }
}
