package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.stock.item.Item;

import java.util.ArrayList;
import java.util.List;

/** Modulo web dell'articolo (POJO con setter: Spring MVC lo riempie dai campi del form). */
public class ItemWebForm {

    private String itemCode;
    private String itemName;
    private String itemGroup;
    private String stockUom;
    private String brand;
    private String description;
    private Double standardRate;
    private Double valuationRate;
    private String valuationMethod;
    private String defaultWarehouse;
    private boolean allowNegativeStock;
    private boolean stockItem = true;
    private Double openingStock;
    private List<BarcodeRow> barcodes = new ArrayList<>();
    private List<UomRow> uoms = new ArrayList<>();

    public static class BarcodeRow {
        private String barcode;
        private String barcodeType;
        private String uom;

        public String getBarcode() { return barcode; }
        public void setBarcode(String barcode) { this.barcode = barcode; }
        public String getBarcodeType() { return barcodeType; }
        public void setBarcodeType(String barcodeType) { this.barcodeType = barcodeType; }
        public String getUom() { return uom; }
        public void setUom(String uom) { this.uom = uom; }
    }

    public static class UomRow {
        private String uom;
        private Double conversionFactor;

        public String getUom() { return uom; }
        public void setUom(String uom) { this.uom = uom; }
        public Double getConversionFactor() { return conversionFactor; }
        public void setConversionFactor(Double conversionFactor) { this.conversionFactor = conversionFactor; }
    }

    public static ItemWebForm of(Item item) {
        ItemWebForm f = new ItemWebForm();
        f.itemCode = item.itemCode();
        f.itemName = item.itemName();
        f.itemGroup = item.itemGroup();
        f.stockUom = item.stockUom();
        f.brand = item.brand();
        f.description = item.description();
        f.standardRate = item.standardRate();
        f.valuationRate = item.valuationRate();
        f.valuationMethod = item.valuationMethod();
        f.defaultWarehouse = item.defaultWarehouse();
        f.allowNegativeStock = Boolean.TRUE.equals(item.allowNegativeStock());
        f.stockItem = item.stockItem();
        for (Item.Barcode b : item.barcodes()) {
            BarcodeRow row = new BarcodeRow();
            row.barcode = b.barcode();
            row.barcodeType = b.barcodeType();
            row.uom = b.uom();
            f.barcodes.add(row);
        }
        for (Item.UomConversion u : item.uoms()) {
            if (u.uom().equals(item.stockUom())) continue; // l'unità di magazzino si aggiunge da sola
            UomRow row = new UomRow();
            row.uom = u.uom();
            row.conversionFactor = u.conversionFactor();
            f.uoms.add(row);
        }
        return f;
    }

    public Item toItem(Boolean disabled) {
        return new Item(itemCode, itemName, itemGroup, stockUom, brand, description, null, stockItem, disabled,
                valuationMethod, valuationRate, standardRate, allowNegativeStock, defaultWarehouse,
                barcodes.stream().filter(b -> b.barcode != null && !b.barcode.isBlank())
                        .map(b -> new Item.Barcode(b.barcode, b.barcodeType, b.uom)).toList(),
                uoms.stream().filter(u -> u.uom != null && !u.uom.isBlank())
                        .map(u -> new Item.UomConversion(u.uom, u.conversionFactor == null ? 0 : u.conversionFactor))
                        .toList(),
                openingStock);
    }

    /** Righe vuote in fondo, da riempire nel modulo. */
    public ItemWebForm withBlankRows() {
        if (barcodes.isEmpty() || barcodes.getLast().barcode != null) barcodes.add(new BarcodeRow());
        if (uoms.isEmpty() || uoms.getLast().uom != null) uoms.add(new UomRow());
        return this;
    }

    public String getItemCode() { return itemCode; }
    public void setItemCode(String itemCode) { this.itemCode = itemCode; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public String getItemGroup() { return itemGroup; }
    public void setItemGroup(String itemGroup) { this.itemGroup = itemGroup; }
    public String getStockUom() { return stockUom; }
    public void setStockUom(String stockUom) { this.stockUom = stockUom; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Double getStandardRate() { return standardRate; }
    public void setStandardRate(Double standardRate) { this.standardRate = standardRate; }
    public Double getValuationRate() { return valuationRate; }
    public void setValuationRate(Double valuationRate) { this.valuationRate = valuationRate; }
    public String getValuationMethod() { return valuationMethod; }
    public void setValuationMethod(String valuationMethod) { this.valuationMethod = valuationMethod; }
    public String getDefaultWarehouse() { return defaultWarehouse; }
    public void setDefaultWarehouse(String defaultWarehouse) { this.defaultWarehouse = defaultWarehouse; }
    public boolean isAllowNegativeStock() { return allowNegativeStock; }
    public void setAllowNegativeStock(boolean allowNegativeStock) { this.allowNegativeStock = allowNegativeStock; }
    public boolean isStockItem() { return stockItem; }
    public void setStockItem(boolean stockItem) { this.stockItem = stockItem; }
    public Double getOpeningStock() { return openingStock; }
    public void setOpeningStock(Double openingStock) { this.openingStock = openingStock; }
    public List<BarcodeRow> getBarcodes() { return barcodes; }
    public void setBarcodes(List<BarcodeRow> barcodes) { this.barcodes = barcodes; }
    public List<UomRow> getUoms() { return uoms; }
    public void setUoms(List<UomRow> uoms) { this.uoms = uoms; }
}
