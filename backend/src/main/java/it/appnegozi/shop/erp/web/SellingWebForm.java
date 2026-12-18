package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.selling.DeliveryNote;
import it.appnegozi.shop.erp.selling.Quotation;
import it.appnegozi.shop.erp.selling.SalesInvoice;
import it.appnegozi.shop.erp.selling.SalesLines;
import it.appnegozi.shop.erp.selling.SalesOrder;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Modulo web dei documenti di vendita (offerta, ordine, DDT, fattura): una testata e righe
 * ripetute ({@code rows[0].item}, ...). Ogni documento usa solo i campi che gli servono.
 */
public class SellingWebForm {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");

    private String customer;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;
    /** Offerta: valida fino al. Ordine: consegna richiesta. Fattura: scadenza. */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate secondDate;
    private String warehouse;
    /** Ordine e fattura: riferimento dell'ordine del cliente. */
    private String reference;
    private String remarks;
    // ---------- fattura ----------
    private String paymentMode;
    private boolean updateStock;
    // ---------- DDT ----------
    private String transportReason;
    private String shipName;
    private String shipAddress;
    private String shipPincode;
    private String shipCity;
    private String shipProvince;
    private String shipCountry;
    private String transportBy;
    private String carrier;
    private String freightTerms;
    private String goodsAppearance;
    private Integer packages;
    private Double grossWeight;
    private Double netWeight;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime transportStart;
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
        private LocalDate deliveryDate;
        private String soDetail;
        private String dnDetail;
        private String returnOf;
        private String batchNo;
        private String serialNo;
        /** Solo da mostrare: da dove viene la riga. */
        private String info;

        public boolean isBlank() {
            return blank(item) && blank(description) && qty == null && rate == null && blank(soDetail)
                    && blank(dnDetail) && blank(returnOf);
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
        public LocalDate getDeliveryDate() { return deliveryDate; }
        public void setDeliveryDate(LocalDate deliveryDate) { this.deliveryDate = deliveryDate; }
        public String getSoDetail() { return soDetail; }
        public void setSoDetail(String soDetail) { this.soDetail = soDetail; }
        public String getDnDetail() { return dnDetail; }
        public void setDnDetail(String dnDetail) { this.dnDetail = dnDetail; }
        public String getReturnOf() { return returnOf; }
        public void setReturnOf(String returnOf) { this.returnOf = returnOf; }
        public String getBatchNo() { return batchNo; }
        public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
        public String getSerialNo() { return serialNo; }
        public void setSerialNo(String serialNo) { this.serialNo = serialNo; }
        public String getInfo() { return info; }
        public void setInfo(String info) { this.info = info; }

        /** La riga viene da un altro documento: articolo e prezzo non si cambiano qui. */
        public boolean isLinked() {
            return !blank(soDetail) || !blank(dnDetail) || !blank(returnOf);
        }
    }

    public SellingWebForm withBlankRows(int atLeast) {
        rows.removeIf(Row::isBlank);
        int blanks = Math.max(1, atLeast - rows.size());
        for (int i = 0; i < blanks; i++) rows.add(new Row());
        return this;
    }

    /** Senza righe vuote in fondo (per DDT da ordini, resi e note di credito). */
    public SellingWebForm withoutBlankRows() {
        rows.removeIf(Row::isBlank);
        return this;
    }

    private List<Row> filled() {
        return rows.stream().filter(r -> !r.isBlank()).toList();
    }

    // ---------- dal modulo web ai moduli dei servizi ----------

    public Quotation.Form toQuotation() {
        return new Quotation.Form(customer, date, secondDate, remarks, lines(false));
    }

    public SalesOrder.Form toOrder() {
        return new SalesOrder.Form(customer, date, secondDate, warehouse, reference, remarks, lines(true));
    }

    private List<SalesLines.Row> lines(boolean withDelivery) {
        return filled().stream().map(r -> new SalesLines.Row(blankToNull(r.item), null, r.qty, blankToNull(r.uom),
                r.rate, r.discountPct, r.vatRate, blankToNull(r.vatNature), withDelivery ? r.deliveryDate : null, null,
                blankToNull(r.description))).toList();
    }

    public DeliveryNote.Form toDeliveryNote() {
        List<DeliveryNote.Row> out = filled().stream().map(r -> new DeliveryNote.Row(blankToNull(r.item), null, r.qty,
                blankToNull(r.uom), r.rate, r.discountPct, r.vatRate, blankToNull(r.vatNature), uuid(r.soDetail),
                uuid(r.returnOf), blankToNull(r.batchNo), blankToNull(r.serialNo), blankToNull(r.description))).toList();
        return new DeliveryNote.Form(customer, date, warehouse, transportReason, shipName, shipAddress, shipPincode,
                shipCity, shipProvince, shipCountry, transportBy, carrier, freightTerms, goodsAppearance, packages,
                grossWeight, netWeight, transportStart == null ? null : transportStart.atZone(ROME).toOffsetDateTime(),
                remarks, out);
    }

    public SalesInvoice.Form toInvoice() {
        List<SalesInvoice.Row> out = filled().stream().map(r -> new SalesInvoice.Row(blankToNull(r.item), null,
                blankToNull(r.description), r.qty, blankToNull(r.uom), r.rate, r.discountPct, r.vatRate,
                blankToNull(r.vatNature), uuid(r.soDetail), uuid(r.dnDetail), uuid(r.returnOf), blankToNull(r.batchNo),
                blankToNull(r.serialNo))).toList();
        return new SalesInvoice.Form(customer, date, secondDate, paymentMode, updateStock, warehouse, reference,
                remarks, out);
    }

    // ---------- dai documenti al modulo web ----------

    public static SellingWebForm of(Quotation q) {
        SellingWebForm f = new SellingWebForm();
        f.customer = q.customer();
        f.date = q.transactionDate();
        f.secondDate = q.validTill();
        f.remarks = q.remarks();
        for (Quotation.Item i : q.items()) {
            f.rows.add(row(i.itemCode(), i.remarks(), i.qty(), i.uom(), i.rate(), i.discountPct(), i.vatRate(),
                    i.vatNature()));
        }
        return f;
    }

    public static SellingWebForm of(SalesOrder o) {
        SellingWebForm f = new SellingWebForm();
        f.customer = o.customer();
        f.date = o.transactionDate();
        f.secondDate = o.deliveryDate();
        f.warehouse = o.setWarehouse();
        f.reference = o.customerPo();
        f.remarks = o.remarks();
        for (SalesOrder.Item i : o.items()) {
            Row r = row(i.itemCode(), i.remarks(), i.qty(), i.uom(), i.rate(), i.discountPct(), i.vatRate(),
                    i.vatNature());
            r.deliveryDate = i.deliveryDate();
            f.rows.add(r);
        }
        return f;
    }

    /** {@code info}: per le righe collegate, da dove vengono (ordine, DDT reso). */
    public static SellingWebForm of(DeliveryNote d, Function<DeliveryNote.Item, String> info) {
        SellingWebForm f = new SellingWebForm();
        f.customer = d.customer();
        f.date = d.postingDate();
        f.warehouse = d.setWarehouse();
        f.transportReason = d.transportReason();
        f.shipName = d.shipName();
        f.shipAddress = d.shipAddress();
        f.shipPincode = d.shipPincode();
        f.shipCity = d.shipCity();
        f.shipProvince = d.shipProvince();
        f.shipCountry = d.shipCountry();
        f.transportBy = d.transportBy();
        f.carrier = d.carrier();
        f.freightTerms = d.freightTerms();
        f.goodsAppearance = d.goodsAppearance();
        f.packages = d.packages();
        f.grossWeight = d.grossWeight();
        f.netWeight = d.netWeight();
        f.transportStart = d.transportStart() == null ? null
                : d.transportStart().atZoneSameInstant(ROME).toLocalDateTime().withSecond(0).withNano(0);
        f.remarks = d.remarks();
        for (DeliveryNote.Item i : d.items()) {
            Row r = row(i.itemCode(), i.remarks(), i.qty(), i.uom(), i.soDetail() == null && i.returnOf() == null
                    ? i.rate() : null, i.soDetail() == null && i.returnOf() == null ? i.discountPct() : null,
                    i.soDetail() == null && i.returnOf() == null ? i.vatRate() : null, i.vatNature());
            r.soDetail = i.soDetail() == null ? null : i.soDetail().toString();
            r.returnOf = i.returnOf() == null ? null : i.returnOf().toString();
            r.batchNo = i.batchNo();
            r.serialNo = i.serialNo();
            r.info = info.apply(i);
            f.rows.add(r);
        }
        return f;
    }

    public static SellingWebForm of(SalesInvoice inv) {
        SellingWebForm f = new SellingWebForm();
        f.customer = inv.customer();
        f.date = inv.postingDate();
        f.secondDate = inv.dueDate();
        f.paymentMode = inv.paymentMode();
        f.updateStock = inv.updateStock();
        f.warehouse = inv.setWarehouse();
        f.reference = inv.customerPo();
        f.remarks = inv.remarks();
        for (SalesInvoice.Item i : inv.items()) {
            Row r = row(i.itemCode(), i.description(), i.qty(), i.uom(), i.rate(), i.discountPct(), i.vatRate(),
                    i.vatNature());
            r.soDetail = i.soDetail() == null ? null : i.soDetail().toString();
            r.dnDetail = i.dnDetail() == null ? null : i.dnDetail().toString();
            r.returnOf = i.returnOf() == null ? null : i.returnOf().toString();
            if (i.dnDetail() == null) {
                r.batchNo = i.batchNo();
                r.serialNo = i.serialNo();
            }
            r.info = i.deliveryNote() != null ? "DDT " + i.deliveryNote()
                    : i.salesOrder() != null ? "Ordine " + i.salesOrder() : null;
            f.rows.add(r);
        }
        return f;
    }

    private static Row row(String item, String description, double qty, String uom, Double rate, Double disc,
                           Double vat, String nature) {
        Row r = new Row();
        r.item = item;
        r.description = description;
        r.qty = qty;
        r.uom = uom;
        r.rate = rate;
        r.discountPct = disc;
        r.vatRate = vat;
        r.vatNature = nature;
        return r;
    }

    private static UUID uuid(String s) {
        if (blank(s)) return null;
        try {
            return UUID.fromString(s.strip());
        } catch (IllegalArgumentException e) {
            throw new ValidationError("Riferimento di riga non valido");
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }

    // ---------- getter e setter (data binding di Spring MVC) ----------

    public String getCustomer() { return customer; }
    public void setCustomer(String customer) { this.customer = customer; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public LocalDate getSecondDate() { return secondDate; }
    public void setSecondDate(LocalDate secondDate) { this.secondDate = secondDate; }
    public String getWarehouse() { return warehouse; }
    public void setWarehouse(String warehouse) { this.warehouse = warehouse; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public String getPaymentMode() { return paymentMode; }
    public void setPaymentMode(String paymentMode) { this.paymentMode = paymentMode; }
    public boolean isUpdateStock() { return updateStock; }
    public void setUpdateStock(boolean updateStock) { this.updateStock = updateStock; }
    public String getTransportReason() { return transportReason; }
    public void setTransportReason(String transportReason) { this.transportReason = transportReason; }
    public String getShipName() { return shipName; }
    public void setShipName(String shipName) { this.shipName = shipName; }
    public String getShipAddress() { return shipAddress; }
    public void setShipAddress(String shipAddress) { this.shipAddress = shipAddress; }
    public String getShipPincode() { return shipPincode; }
    public void setShipPincode(String shipPincode) { this.shipPincode = shipPincode; }
    public String getShipCity() { return shipCity; }
    public void setShipCity(String shipCity) { this.shipCity = shipCity; }
    public String getShipProvince() { return shipProvince; }
    public void setShipProvince(String shipProvince) { this.shipProvince = shipProvince; }
    public String getShipCountry() { return shipCountry; }
    public void setShipCountry(String shipCountry) { this.shipCountry = shipCountry; }
    public String getTransportBy() { return transportBy; }
    public void setTransportBy(String transportBy) { this.transportBy = transportBy; }
    public String getCarrier() { return carrier; }
    public void setCarrier(String carrier) { this.carrier = carrier; }
    public String getFreightTerms() { return freightTerms; }
    public void setFreightTerms(String freightTerms) { this.freightTerms = freightTerms; }
    public String getGoodsAppearance() { return goodsAppearance; }
    public void setGoodsAppearance(String goodsAppearance) { this.goodsAppearance = goodsAppearance; }
    public Integer getPackages() { return packages; }
    public void setPackages(Integer packages) { this.packages = packages; }
    public Double getGrossWeight() { return grossWeight; }
    public void setGrossWeight(Double grossWeight) { this.grossWeight = grossWeight; }
    public Double getNetWeight() { return netWeight; }
    public void setNetWeight(Double netWeight) { this.netWeight = netWeight; }
    public LocalDateTime getTransportStart() { return transportStart; }
    public void setTransportStart(LocalDateTime transportStart) { this.transportStart = transportStart; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> rows) { this.rows = rows; }
}
