/*
 * Tradotto da ERPNext (erpnext/stock/valuation.py: StockBin, QTY, RATE).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.stock.valuation;

/**
 * Un "mucchio" di merce entrata allo stesso costo: [quantità, costo unitario].
 * In ERPNext è una lista di due numeri; qui è mutabile come in Python,
 * perché la coda FIFO modifica la quantità dell'ultimo mucchio.
 */
public final class StockBin {

    double qty;
    double rate;

    public StockBin(double qty, double rate) {
        this.qty = qty;
        this.rate = rate;
    }

    public double qty() {
        return qty;
    }

    public double rate() {
        return rate;
    }

    public StockBin copy() {
        return new StockBin(qty, rate);
    }

    /** Formato salvato nella colonna {@code stock_queue}: [qty, rate]. */
    public double[] toArray() {
        return new double[]{qty, rate};
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StockBin bin && bin.qty == qty && bin.rate == rate;
    }

    @Override
    public int hashCode() {
        return Double.hashCode(qty) * 31 + Double.hashCode(rate);
    }

    @Override
    public String toString() {
        return "[" + qty + ", " + rate + "]";
    }
}
