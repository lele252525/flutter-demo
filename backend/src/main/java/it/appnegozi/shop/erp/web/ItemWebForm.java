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
    // lotti e numeri di serie
    private boolean hasBatchNo;
    private boolean createNewBatch;
    private String batchNumberSeries;
    private boolean hasExpiryDate;
    private Integer shelfLifeInDays;
    private boolean hasSerialNo;
    private String serialNoSeries;
    // varianti: per il modello solo gli attributi, per la variante anche i valori
    private boolean hasVariants;
    private String variantOf;
    private List<AttributeRow> attributes = new ArrayList<>();
    // scorte e riordino
    private Double safetyStock;
    private Integer leadTimeDays;
    private Double minOrderQty;
    private boolean planningItem;
    private List<ReorderRow> reorderLevels = new ArrayList<>();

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

    public static class AttributeRow {
        private String attribute;
        private String attributeValue;

        public String getAttribute() { return attribute; }
        public void setAttribute(String attribute) { this.attribute = attribute; }
        public String getAttributeValue() { return attributeValue; }
        public void setAttributeValue(String attributeValue) { this.attributeValue = attributeValue; }
    }

    public static class ReorderRow {
        private String warehouse;
        private Double warehouseReorderLevel;
        private Double warehouseReorderQty;
        private String materialRequestType = "Purchase";

        public String getWarehouse() { return warehouse; }
        public void setWarehouse(String warehouse) { this.warehouse = warehouse; }
        public Double getWarehouseReorderLevel() { return warehouseReorderLevel; }
        public void setWarehouseReorderLevel(Double v) { this.warehouseReorderLevel = v; }
        public Double getWarehouseReorderQty() { return warehouseReorderQty; }
        public void setWarehouseReorderQty(Double v) { this.warehouseReorderQty = v; }
        public String getMaterialRequestType() { return materialRequestType; }
        public void setMaterialRequestType(String v) { this.materialRequestType = v; }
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
        f.hasBatchNo = item.batched();
        f.createNewBatch = Boolean.TRUE.equals(item.createNewBatch());
        f.batchNumberSeries = item.batchNumberSeries();
        f.hasExpiryDate = Boolean.TRUE.equals(item.hasExpiryDate());
        f.shelfLifeInDays = item.shelfLifeInDays();
        f.hasSerialNo = item.serialized();
        f.serialNoSeries = item.serialNoSeries();
        f.hasVariants = item.template();
        f.variantOf = item.variantOf();
        for (Item.VariantAttribute a : item.attributesOrEmpty()) {
            AttributeRow row = new AttributeRow();
            row.attribute = a.attribute();
            row.attributeValue = a.attributeValue();
            f.attributes.add(row);
        }
        f.safetyStock = item.safetyStock();
        f.leadTimeDays = item.leadTimeDays();
        f.minOrderQty = item.minOrderQty();
        f.planningItem = item.planning();
        for (Item.Reorder r : item.reorderOrEmpty()) {
            ReorderRow row = new ReorderRow();
            row.warehouse = r.warehouse();
            row.warehouseReorderLevel = r.warehouseReorderLevel();
            row.warehouseReorderQty = r.warehouseReorderQty();
            row.materialRequestType = r.materialRequestType();
            f.reorderLevels.add(row);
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
                openingStock,
                hasBatchNo, createNewBatch, batchNumberSeries, hasExpiryDate, shelfLifeInDays,
                hasSerialNo, serialNoSeries,
                hasVariants, variantOf == null || variantOf.isBlank() ? null : variantOf,
                attributes.stream().filter(a -> a.attribute != null && !a.attribute.isBlank())
                        .map(a -> new Item.VariantAttribute(a.attribute, a.attributeValue)).toList(),
                safetyStock, leadTimeDays, minOrderQty,
                reorderLevels.stream().filter(r -> r.warehouse != null && !r.warehouse.isBlank())
                        .map(r -> new Item.Reorder(r.warehouse,
                                r.warehouseReorderLevel == null ? 0 : r.warehouseReorderLevel,
                                r.warehouseReorderQty == null ? 0 : r.warehouseReorderQty, r.materialRequestType))
                        .toList(),
                planningItem);
    }

    /** Righe vuote in fondo, da riempire nel modulo. */
    public ItemWebForm withBlankRows() {
        if (barcodes.isEmpty() || barcodes.getLast().barcode != null) barcodes.add(new BarcodeRow());
        if (uoms.isEmpty() || uoms.getLast().uom != null) uoms.add(new UomRow());
        if (reorderLevels.isEmpty() || reorderLevels.getLast().warehouse != null) reorderLevels.add(new ReorderRow());
        // il modello: fino a tre attributi (es. Taglia, Colore, Materiale)
        if (variantOf == null) while (attributes.size() < 3) attributes.add(new AttributeRow());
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
    public boolean isHasBatchNo() { return hasBatchNo; }
    public void setHasBatchNo(boolean v) { this.hasBatchNo = v; }
    public boolean isCreateNewBatch() { return createNewBatch; }
    public void setCreateNewBatch(boolean v) { this.createNewBatch = v; }
    public String getBatchNumberSeries() { return batchNumberSeries; }
    public void setBatchNumberSeries(String v) { this.batchNumberSeries = v; }
    public boolean isHasExpiryDate() { return hasExpiryDate; }
    public void setHasExpiryDate(boolean v) { this.hasExpiryDate = v; }
    public Integer getShelfLifeInDays() { return shelfLifeInDays; }
    public void setShelfLifeInDays(Integer v) { this.shelfLifeInDays = v; }
    public boolean isHasSerialNo() { return hasSerialNo; }
    public void setHasSerialNo(boolean v) { this.hasSerialNo = v; }
    public String getSerialNoSeries() { return serialNoSeries; }
    public void setSerialNoSeries(String v) { this.serialNoSeries = v; }
    public boolean isHasVariants() { return hasVariants; }
    public void setHasVariants(boolean v) { this.hasVariants = v; }
    public String getVariantOf() { return variantOf; }
    public void setVariantOf(String v) { this.variantOf = v; }
    public List<AttributeRow> getAttributes() { return attributes; }
    public void setAttributes(List<AttributeRow> v) { this.attributes = v; }
    public Double getSafetyStock() { return safetyStock; }
    public void setSafetyStock(Double v) { this.safetyStock = v; }
    public Integer getLeadTimeDays() { return leadTimeDays; }
    public void setLeadTimeDays(Integer v) { this.leadTimeDays = v; }
    public Double getMinOrderQty() { return minOrderQty; }
    public void setMinOrderQty(Double v) { this.minOrderQty = v; }
    public boolean isPlanningItem() { return planningItem; }
    public void setPlanningItem(boolean v) { this.planningItem = v; }
    public List<ReorderRow> getReorderLevels() { return reorderLevels; }
    public void setReorderLevels(List<ReorderRow> v) { this.reorderLevels = v; }
}
