/*
 * Tradotto da ERPNext (erpnext/stock/doctype/item/item.json, item_barcode.json,
 * uom_conversion_detail.json). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: record Java con i soli campi del negozio.
 */
package it.appnegozi.shop.erp.stock.item;

import java.util.List;

/**
 * Un articolo con le sue tabelle figlie (codici a barre e conversioni di unità).
 * È anche il modulo che arriva dall'app/dal web per creare o modificare
 * ({@code openingStock} vale solo in creazione).
 */
public record Item(
        String itemCode,
        String itemName,
        String itemGroup,
        String stockUom,
        String brand,
        String description,
        String image,
        Boolean isStockItem,
        Boolean disabled,
        String valuationMethod,
        Double valuationRate,
        Double standardRate,
        Boolean allowNegativeStock,
        String defaultWarehouse,
        List<Barcode> barcodes,
        List<UomConversion> uoms,
        Double openingStock) {

    /** Codice a barre (Item Barcode). {@code uom}: la confezione che rappresenta (es. "Conf" da 6). */
    public record Barcode(String barcode, String barcodeType, String uom) {
    }

    /** 1 {@code uom} = {@code conversionFactor} unità di magazzino (UOM Conversion Detail). */
    public record UomConversion(String uom, double conversionFactor) {
    }

    public boolean stockItem() {
        return isStockItem == null || isStockItem;
    }
}
