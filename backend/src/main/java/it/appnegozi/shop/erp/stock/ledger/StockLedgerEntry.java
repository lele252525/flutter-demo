/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_ledger_entry/stock_ledger_entry.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.stock.ledger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Una riga del registro di magazzino. È mutabile come il dizionario di
 * ERPNext: il ricalcolo ({@link StockLedger}) ne aggiorna saldo e costi.
 */
public class StockLedgerEntry {

    public UUID name;
    public String itemCode;
    public String warehouse;
    public LocalDate postingDate;
    public LocalTime postingTime;
    public String voucherType;
    public String voucherNo;
    public UUID voucherDetailNo;
    /** + entra, - esce; in unità di magazzino. */
    public double actualQty;
    public double qtyAfterTransaction;
    public double incomingRate;
    public double outgoingRate;
    public double valuationRate;
    public double stockValue;
    public double stockValueDifference;
    /** Coda FIFO/LIFO in JSON: [[qty, rate], ...]. */
    public String stockQueue = "[]";
    public String stockUom;
    /** Gamba in entrata di un trasferimento: il costo si prende dalla gamba in uscita. */
    public boolean recalculateRate;
    public boolean isCancelled;
    /** Lotto (Batch) della voce, se l'articolo è gestito a lotti. */
    public String batchNo;
    /** Numeri di serie della voce: tanti quanti i pezzi ({@code |actualQty|}). */
    public List<String> serialNos;
    public OffsetDateTime creation;

    public LocalDateTime postingDatetime() {
        return LocalDateTime.of(postingDate, postingTime);
    }

    /** Copia per lo storno all'annullamento. */
    public StockLedgerEntry copy() {
        StockLedgerEntry c = new StockLedgerEntry();
        c.itemCode = itemCode;
        c.warehouse = warehouse;
        c.postingDate = postingDate;
        c.postingTime = postingTime;
        c.voucherType = voucherType;
        c.voucherNo = voucherNo;
        c.voucherDetailNo = voucherDetailNo;
        c.actualQty = actualQty;
        c.qtyAfterTransaction = qtyAfterTransaction;
        c.incomingRate = incomingRate;
        c.outgoingRate = outgoingRate;
        c.valuationRate = valuationRate;
        c.stockValue = stockValue;
        c.stockValueDifference = stockValueDifference;
        c.stockQueue = stockQueue;
        c.stockUom = stockUom;
        c.recalculateRate = recalculateRate;
        c.batchNo = batchNo;
        c.serialNos = serialNos;
        return c;
    }
}
