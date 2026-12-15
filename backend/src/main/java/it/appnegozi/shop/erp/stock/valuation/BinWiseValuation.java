/*
 * Tradotto da ERPNext (erpnext/stock/valuation.py: BinWiseValuation, round_rate,
 * round_off_if_near_zero). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.stock.valuation;

import it.appnegozi.shop.erp.core.Flt;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * Valorizzazione "a mucchi" (FIFO o LIFO): la merce in magazzino è una lista
 * di {@link StockBin}, ognuno con la sua quantità e il suo costo.
 */
public abstract sealed class BinWiseValuation permits FifoValuation, LifoValuation {

    protected final List<StockBin> bins;

    protected BinWiseValuation(List<StockBin> state) {
        this.bins = state != null ? state : new ArrayList<>();
    }

    /** Entra merce: {@code qty} pezzi al costo {@code rate}. */
    public abstract void addStock(double qty, double rate);

    /**
     * Esce merce: restituisce i mucchi consumati (quantità e costo di ciascuno).
     *
     * @param outgoingRate         costo da preferire (FIFO: un mucchio con questo costo, se c'è)
     * @param rateGenerator        costo da usare se il magazzino è vuoto
     * @param isReturnPurchaseEntry reso a fornitore: si toglie dal mucchio con il costo indicato
     */
    public abstract List<StockBin> removeStock(double qty, double outgoingRate, DoubleSupplier rateGenerator,
                                               boolean isReturnPurchaseEntry);

    public List<StockBin> removeStock(double qty) {
        return removeStock(qty, 0.0, null, false);
    }

    /** Lo stato attuale (la coda o la pila). */
    public List<StockBin> state() {
        return bins;
    }

    /** {@code get_total_stock_and_value}: quantità e valore totali. */
    public double[] totalStockAndValue() {
        double totalQty = 0.0;
        double totalValue = 0.0;
        for (StockBin bin : bins) {
            totalQty += bin.qty;
            totalValue += bin.qty * bin.rate;
        }
        return new double[]{roundOffIfNearZero(totalQty), roundOffIfNearZero(totalValue)};
    }

    /** Comune a FIFO e LIFO: aggiunge in fondo, unendo al mucchio con lo stesso costo. */
    protected void appendStock(double qty, double rate) {
        if (bins.isEmpty()) {
            bins.add(new StockBin(0, 0));
        }
        StockBin last = bins.getLast();
        if (last.rate == rate) {
            // l'ultimo mucchio ha lo stesso costo: si uniscono
            last.qty += qty;
        } else if (last.qty > 0) {
            // giacenza positiva: nuovo mucchio
            bins.add(new StockBin(qty, rate));
        } else {
            // giacenza negativa: la merce che entra copre prima il "buco"
            double balance = last.qty + qty;
            if (balance > 0) {
                bins.set(bins.size() - 1, new StockBin(balance, rate));
            } else {
                last.qty = balance; // ancora negativa: resta il costo di prima
            }
        }
    }

    /** {@code round_rate}: arrotonda il costo alla precisione del database per confrontarlo. */
    public static double roundRate(double rate) {
        return Flt.commercial(rate, 9);
    }

    /** {@code round_off_if_near_zero}: azzera i numeri piccolissimi (errori di virgola mobile). */
    public static double roundOffIfNearZero(double number) {
        return roundOffIfNearZero(number, 7);
    }

    public static double roundOffIfNearZero(double number, int precision) {
        return Math.abs(number) < 1.0 / Math.pow(10, precision) ? 0.0 : number;
    }

    @Override
    public String toString() {
        return bins.toString();
    }
}
