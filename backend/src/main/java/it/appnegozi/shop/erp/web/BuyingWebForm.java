package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.buying.BuyingReports;
import it.appnegozi.shop.erp.buying.PurchaseInvoice;
import it.appnegozi.shop.erp.buying.PurchaseOrder;
import it.appnegozi.shop.erp.buying.PurchaseReceipt;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Modulo web dei documenti d'acquisto (ordine, ricevimento, fattura) e delle proposte
 * d'ordine: una testata e righe ripetute ({@code rows[0].item}, {@code rows[1].item}, ...).
 * Ogni documento usa solo i campi che gli servono, come un DTO di Spring MVC "largo".
 */
public class BuyingWebForm {

    private String supplier;
    /** Data del documento: ordine, ricevimento o fattura del fornitore. */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;
    /** Ordine: consegna prevista. Fattura: data di registrazione. */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate secondDate;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dueDate;
    private String warehouse;
    /** Ordine: riferimento del fornitore. Ricevimento: DDT. Fattura: numero. */
    private String reference;
    private String remarks;
    private List<Row> rows = new ArrayList<>();

    public static class Row {
        private String item;
        private String description;
        private Double qty;
        private String uom;
        private Double rate;
        private Double discountPct;
        private Double vatRate;
        private String vatNature;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate scheduleDate;
        private String warehouse;
        private String supplier;
        private boolean selected;
        private String orderItem;
        private String receiptItem;
        private String batchNo;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate expiryDate;
        private String serialNo;
        /** Solo da mostrare: da dove viene la riga (es. "PUR-ORD-2026-00001, restano 6 Pz"). */
        private String info;

        public boolean isBlank() {
            return blank(item) && blank(description) && qty == null && rate == null && blank(orderItem)
                    && blank(receiptItem);
        }

        public String getItem() { return item; }
        public void setItem(String item) { this.item = item; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public Double getQty() { return qty; }
        public void setQty(Double qty) { this.qty = qty; }
        public String getUom() { return uom; }
        public void setUom(String uom) { this.uom = uom; }
        public Double getRate() { return rate; }
        public void setRate(Double rate) { this.rate = rate; }
        public Double getDiscountPct() { return discountPct; }
        public void setDiscountPct(Double discountPct) { this.discountPct = discountPct; }
        public Double getVatRate() { return vatRate; }
        public void setVatRate(Double vatRate) { this.vatRate = vatRate; }
        public String getVatNature() { return vatNature; }
        public void setVatNature(String vatNature) { this.vatNature = vatNature; }
        public LocalDate getScheduleDate() { return scheduleDate; }
        public void setScheduleDate(LocalDate scheduleDate) { this.scheduleDate = scheduleDate; }
        public String getWarehouse() { return warehouse; }
        public void setWarehouse(String warehouse) { this.warehouse = warehouse; }
        public String getSupplier() { return supplier; }
        public void setSupplier(String supplier) { this.supplier = supplier; }
        public boolean isSelected() { return selected; }
        public void setSelected(boolean selected) { this.selected = selected; }
        public String getOrderItem() { return orderItem; }
        public void setOrderItem(String orderItem) { this.orderItem = orderItem; }
        public String getReceiptItem() { return receiptItem; }
        public void setReceiptItem(String receiptItem) { this.receiptItem = receiptItem; }
        public String getBatchNo() { return batchNo; }
        public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
        public String getSerialNo() { return serialNo; }
        public void setSerialNo(String serialNo) { this.serialNo = serialNo; }
        public String getInfo() { return info; }
        public void setInfo(String info) { this.info = info; }
    }

    /** Righe vuote in fondo per scrivere (il JavaScript ne aggiunge altre). */
    public BuyingWebForm withBlankRows(int atLeast) {
        rows.removeIf(Row::isBlank);
        int blanks = Math.max(1, atLeast - rows.size());
        for (int i = 0; i < blanks; i++) rows.add(new Row());
        return this;
    }

    public List<Row> filledRows() {
        return rows.stream().filter(r -> !r.isBlank()).toList();
    }

    // ---------- dal modulo web ai moduli dei servizi ----------

    /** "articolo" può essere il codice o il codice a barre (come nei movimenti). */
    private static String[] codeOrBarcode(String typed, ItemRepository items) {
        if (blank(typed)) return new String[]{null, null};
        String t = typed.strip();
        return items.find(t).isPresent() ? new String[]{t, null} : new String[]{null, t};
    }

    public PurchaseOrder.Form toOrder(ItemRepository items) {
        List<PurchaseOrder.Row> out = filledRows().stream().map(r -> {
            String[] c = codeOrBarcode(r.item, items);
            return new PurchaseOrder.Row(c[0], c[1], r.qty, blankToNull(r.uom), r.rate, r.discountPct, r.vatRate,
                    r.scheduleDate, blankToNull(r.warehouse), blankToNull(r.description));
        }).toList();
        return new PurchaseOrder.Form(blankToNull(supplier), date, secondDate, blankToNull(warehouse),
                blankToNull(reference), blankToNull(remarks), out);
    }

    public PurchaseReceipt.Form toReceipt(ItemRepository items) {
        List<PurchaseReceipt.Row> out = filledRows().stream().map(r -> {
            String[] c = codeOrBarcode(r.item, items);
            return new PurchaseReceipt.Row(c[0], c[1], r.qty, blankToNull(r.uom), r.rate, r.vatRate,
                    blankToNull(r.warehouse), uuid(r.orderItem), blankToNull(r.batchNo), r.expiryDate,
                    blankToNull(r.serialNo), null);
        }).toList();
        return new PurchaseReceipt.Form(blankToNull(supplier), date, blankToNull(warehouse), blankToNull(reference),
                blankToNull(remarks), out);
    }

    public PurchaseInvoice.Form toInvoice() {
        List<PurchaseInvoice.Row> out = filledRows().stream().map(r -> new PurchaseInvoice.Row(
                blankToNull(r.item), blankToNull(r.description), r.qty, blankToNull(r.uom), r.rate, r.vatRate,
                blankToNull(r.vatNature), uuid(r.orderItem), uuid(r.receiptItem))).toList();
        return new PurchaseInvoice.Form(blankToNull(supplier), blankToNull(reference), date, secondDate, dueDate,
                blankToNull(remarks), out);
    }

    /** Le proposte spuntate, con fornitore e quantità eventualmente cambiati. */
    public List<BuyingReports.Choice> toChoices() {
        return rows.stream().filter(r -> r.selected && !blank(r.item))
                .map(r -> new BuyingReports.Choice(r.item.strip(), blankToNull(r.warehouse), blankToNull(r.supplier),
                        r.qty, blankToNull(r.uom)))
                .toList();
    }

    // ---------- dai documenti al modulo web ----------

    public static BuyingWebForm of(PurchaseOrder o) {
        BuyingWebForm f = new BuyingWebForm();
        f.supplier = o.supplier();
        f.date = o.transactionDate();
        f.secondDate = o.scheduleDate();
        f.warehouse = o.setWarehouse();
        f.reference = o.supplierReference();
        f.remarks = o.remarks();
        for (PurchaseOrder.Item i : o.items()) {
            Row r = new Row();
            r.item = i.itemCode();
            r.qty = i.qty();
            r.uom = i.uom();
            r.rate = i.rate();
            r.discountPct = i.discountPct() == 0 ? null : i.discountPct();
            r.vatRate = i.vatRate();
            r.scheduleDate = i.scheduleDate();
            r.warehouse = i.warehouse();
            r.description = i.remarks();
            f.rows.add(r);
        }
        return f;
    }

    /** Dal modulo del servizio (già compilato dall'ordine) o da un ricevimento in bozza. */
    public static BuyingWebForm of(PurchaseReceipt.Form p, java.util.function.Function<UUID, String> info) {
        BuyingWebForm f = new BuyingWebForm();
        f.supplier = p.supplier();
        f.date = p.postingDate();
        f.warehouse = p.setWarehouse();
        f.reference = p.supplierDeliveryNote();
        f.remarks = p.remarks();
        for (PurchaseReceipt.Row i : p.items()) {
            Row r = new Row();
            r.item = i.itemCode() != null ? i.itemCode() : i.barcode();
            r.qty = i.qty();
            r.uom = i.uom();
            r.rate = i.rate();
            r.vatRate = i.vatRate();
            r.warehouse = i.warehouse();
            r.orderItem = i.purchaseOrderItem() == null ? null : i.purchaseOrderItem().toString();
            r.batchNo = i.batchNo();
            r.expiryDate = i.expiryDate();
            r.serialNo = i.serialNo();
            r.info = i.purchaseOrderItem() == null ? null : info.apply(i.purchaseOrderItem());
            f.rows.add(r);
        }
        return f;
    }

    public static BuyingWebForm of(PurchaseReceipt p) {
        BuyingWebForm f = new BuyingWebForm();
        f.supplier = p.supplier();
        f.date = p.postingDate();
        f.warehouse = p.setWarehouse();
        f.reference = p.supplierDeliveryNote();
        f.remarks = p.remarks();
        for (PurchaseReceipt.Item i : p.items()) {
            Row r = new Row();
            r.item = i.itemCode();
            r.qty = i.qty();
            r.uom = i.uom();
            r.rate = i.rate();
            r.vatRate = i.vatRate();
            r.warehouse = i.warehouse();
            r.orderItem = i.purchaseOrderItem() == null ? null : i.purchaseOrderItem().toString();
            r.info = i.purchaseOrder();
            r.batchNo = i.batchNo();
            r.expiryDate = i.expiryDate();
            r.serialNo = i.serialNo();
            f.rows.add(r);
        }
        return f;
    }

    public static BuyingWebForm of(PurchaseInvoice.Form p) {
        BuyingWebForm f = new BuyingWebForm();
        f.supplier = p.supplier();
        f.reference = p.billNo();
        f.date = p.billDate();
        f.secondDate = p.postingDate();
        f.dueDate = p.dueDate();
        f.remarks = p.remarks();
        for (PurchaseInvoice.Row i : p.items()) {
            Row r = new Row();
            r.item = i.itemCode();
            r.description = i.description();
            r.qty = i.qty();
            r.uom = i.uom();
            r.rate = i.rate();
            r.vatRate = i.vatRate();
            r.vatNature = i.vatNature();
            r.orderItem = i.purchaseOrderItem() == null ? null : i.purchaseOrderItem().toString();
            r.receiptItem = i.purchaseReceiptItem() == null ? null : i.purchaseReceiptItem().toString();
            f.rows.add(r);
        }
        return f;
    }

    public static BuyingWebForm of(PurchaseInvoice p) {
        BuyingWebForm f = new BuyingWebForm();
        f.supplier = p.supplier();
        f.reference = p.billNo();
        f.date = p.billDate();
        f.secondDate = p.postingDate();
        f.dueDate = p.dueDate();
        f.remarks = p.remarks();
        for (PurchaseInvoice.Item i : p.items()) {
            Row r = new Row();
            r.item = i.itemCode();
            r.description = i.description();
            r.qty = i.qty();
            r.uom = i.uom();
            r.rate = i.rate();
            r.vatRate = i.vatRate();
            r.vatNature = i.vatNature();
            r.orderItem = i.purchaseOrderItem() == null ? null : i.purchaseOrderItem().toString();
            r.receiptItem = i.purchaseReceiptItem() == null ? null : i.purchaseReceiptItem().toString();
            r.info = i.purchaseReceipt() != null ? i.purchaseReceipt() : i.purchaseOrder();
            f.rows.add(r);
        }
        return f;
    }

    /** Le proposte come righe da spuntare (spuntate quelle con un fornitore). */
    public static BuyingWebForm ofProposals(List<BuyingReports.Proposal> proposals) {
        BuyingWebForm f = new BuyingWebForm();
        for (BuyingReports.Proposal p : proposals) {
            Row r = new Row();
            r.item = p.itemCode();
            r.qty = p.qty();
            r.uom = p.uom();
            r.warehouse = p.warehouse();
            r.supplier = p.supplier();
            r.selected = p.supplier() != null;
            f.rows.add(r);
        }
        return f;
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }

    private static UUID uuid(String s) {
        if (blank(s)) return null;
        try {
            return UUID.fromString(s.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public String getSupplier() { return supplier; }
    public void setSupplier(String supplier) { this.supplier = supplier; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public LocalDate getSecondDate() { return secondDate; }
    public void setSecondDate(LocalDate secondDate) { this.secondDate = secondDate; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public String getWarehouse() { return warehouse; }
    public void setWarehouse(String warehouse) { this.warehouse = warehouse; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> rows) { this.rows = rows; }
}
