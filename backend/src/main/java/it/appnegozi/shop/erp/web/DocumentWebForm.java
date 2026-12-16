package it.appnegozi.shop.erp.web;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Modulo web di movimenti e inventari: testata e righe ripetute
 * ({@code rows[0].item}, {@code rows[1].item}, ...).
 */
public class DocumentWebForm {

    private String purpose;
    private boolean setPostingTime;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate postingDate;
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime postingTime;
    private String fromWarehouse;
    private String toWarehouse;
    private String remarks;
    private List<Row> rows = new ArrayList<>();

    /** Una riga: l'articolo si scrive come codice articolo o codice a barre. */
    public static class Row {
        private String item;
        private Double qty;
        private String uom;
        private Double rate;
        private String warehouse;
        private String batchNo;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate expiryDate;
        private String serialNo;

        public boolean isBlank() {
            return (item == null || item.isBlank()) && qty == null;
        }

        public String getItem() { return item; }
        public void setItem(String item) { this.item = item; }
        public Double getQty() { return qty; }
        public void setQty(Double qty) { this.qty = qty; }
        public String getUom() { return uom; }
        public void setUom(String uom) { this.uom = uom; }
        public Double getRate() { return rate; }
        public void setRate(Double rate) { this.rate = rate; }
        public String getWarehouse() { return warehouse; }
        public void setWarehouse(String warehouse) { this.warehouse = warehouse; }
        public String getBatchNo() { return batchNo; }
        public void setBatchNo(String batchNo) { this.batchNo = batchNo; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
        public String getSerialNo() { return serialNo; }
        public void setSerialNo(String serialNo) { this.serialNo = serialNo; }
    }

    /** Qualche riga vuota in fondo per scrivere (il JavaScript ne aggiunge altre). */
    public DocumentWebForm withBlankRows(int atLeast) {
        rows.removeIf(Row::isBlank);
        int blanks = Math.max(1, atLeast - rows.size());
        for (int i = 0; i < blanks; i++) rows.add(new Row());
        return this;
    }

    public List<Row> filledRows() {
        return rows.stream().filter(r -> !r.isBlank()).toList();
    }

    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public boolean isSetPostingTime() { return setPostingTime; }
    public void setSetPostingTime(boolean setPostingTime) { this.setPostingTime = setPostingTime; }
    public LocalDate getPostingDate() { return postingDate; }
    public void setPostingDate(LocalDate postingDate) { this.postingDate = postingDate; }
    public LocalTime getPostingTime() { return postingTime; }
    public void setPostingTime(LocalTime postingTime) { this.postingTime = postingTime; }
    public String getFromWarehouse() { return fromWarehouse; }
    public void setFromWarehouse(String fromWarehouse) { this.fromWarehouse = fromWarehouse; }
    public String getToWarehouse() { return toWarehouse; }
    public void setToWarehouse(String toWarehouse) { this.toWarehouse = toWarehouse; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> rows) { this.rows = rows; }
}
