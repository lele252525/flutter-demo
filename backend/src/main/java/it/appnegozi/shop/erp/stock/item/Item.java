/*
 * Tradotto da ERPNext (erpnext/stock/doctype/item/item.json, item_barcode.json,
 * uom_conversion_detail.json, item_variant_attribute.json, item_reorder.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: record Java con i soli campi del negozio.
 */
package it.appnegozi.shop.erp.stock.item;

import java.util.List;

/**
 * Un articolo con le sue tabelle figlie (codici a barre, conversioni di unità,
 * attributi delle varianti, livelli di riordino). È anche il modulo che arriva
 * dall'app/dal web per creare o modificare ({@code openingStock} vale solo in creazione).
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
        Double openingStock,
        // ---- tracciabilità ----
        Boolean hasBatchNo,
        Boolean createNewBatch,
        String batchNumberSeries,
        Boolean hasExpiryDate,
        Integer shelfLifeInDays,
        Boolean hasSerialNo,
        String serialNoSeries,
        // ---- varianti ----
        Boolean hasVariants,
        String variantOf,
        List<VariantAttribute> attributes,
        // ---- scorte e riordino ----
        Double safetyStock,
        Integer leadTimeDays,
        Double minOrderQty,
        List<Reorder> reorderLevels,
        // ---- distinta base ----
        /** Codice fittizio (famiglia, prodotto medio): ha una distinta di pianificazione, non si tiene a magazzino. */
        Boolean isPlanningItem) {

    /** Codice a barre (Item Barcode). {@code uom}: la confezione che rappresenta (es. "Conf" da 6). */
    public record Barcode(String barcode, String barcodeType, String uom) {
    }

    /** 1 {@code uom} = {@code conversionFactor} unità di magazzino (UOM Conversion Detail). */
    public record UomConversion(String uom, double conversionFactor) {
    }

    /** Attributo di un modello (valore vuoto) o di una variante (Taglia = M). */
    public record VariantAttribute(String attribute, String attributeValue) {
    }

    /**
     * Livello di riordino in un magazzino (Item Reorder): quando la quantità prevista scende
     * sotto {@code warehouseReorderLevel} si propone di riordinarne {@code warehouseReorderQty}.
     * {@code materialRequestType}: Purchase (acquisto), Transfer (trasferimento), Manufacture (produzione).
     */
    public record Reorder(String warehouse, double warehouseReorderLevel, double warehouseReorderQty,
                          String materialRequestType) {
    }

    public static final List<String> REORDER_TYPES = List.of("Purchase", "Transfer", "Manufacture");

    public boolean stockItem() {
        return isStockItem == null || isStockItem;
    }

    public boolean batched() {
        return Boolean.TRUE.equals(hasBatchNo);
    }

    public boolean serialized() {
        return Boolean.TRUE.equals(hasSerialNo);
    }

    public boolean planning() {
        return Boolean.TRUE.equals(isPlanningItem);
    }

    public boolean template() {
        return Boolean.TRUE.equals(hasVariants);
    }

    public List<VariantAttribute> attributesOrEmpty() {
        return attributes == null ? List.of() : attributes;
    }

    public List<Reorder> reorderOrEmpty() {
        return reorderLevels == null ? List.of() : reorderLevels;
    }

    /** Copia con un altro stato di disattivazione. */
    public Item withDisabled(boolean value) {
        return new Item(itemCode, itemName, itemGroup, stockUom, brand, description, image, isStockItem, value,
                valuationMethod, valuationRate, standardRate, allowNegativeStock, defaultWarehouse, barcodes, uoms, null,
                hasBatchNo, createNewBatch, batchNumberSeries, hasExpiryDate, shelfLifeInDays, hasSerialNo,
                serialNoSeries, hasVariants, variantOf, attributes, safetyStock, leadTimeDays, minOrderQty,
                reorderLevels, isPlanningItem);
    }

    /** La variante di un modello: copia i campi del modello con codice, nome, attributi e codici propri. */
    public Item asVariant(String code, String name, List<VariantAttribute> values, List<Barcode> ownBarcodes) {
        return new Item(code, name, itemGroup, stockUom, brand, description, image, isStockItem, false,
                valuationMethod, valuationRate, standardRate, allowNegativeStock, defaultWarehouse, ownBarcodes, uoms,
                null, hasBatchNo, createNewBatch, batchNumberSeries, hasExpiryDate, shelfLifeInDays, hasSerialNo,
                serialNoSeries, false, itemCode, values, safetyStock, leadTimeDays, minOrderQty, reorderLevels,
                false);
    }
}
