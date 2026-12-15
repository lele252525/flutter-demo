/*
 * Tradotto da ERPNext (erpnext/stock/valuation.py: LIFOValuation).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.stock.valuation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * LIFO (ultimo entrato, primo uscito): esce prima la merce entrata per ultima.
 * È una pila: si aggiunge e si toglie dalla fine della lista.
 */
public final class LifoValuation extends BinWiseValuation {

    public LifoValuation(List<StockBin> state) {
        super(state);
    }

    @Override
    public void addStock(double qty, double rate) {
        appendStock(qty, rate); // stesso comportamento del FIFO
    }

    @Override
    public List<StockBin> removeStock(double qty, double outgoingRate, DoubleSupplier rateGenerator,
                                      boolean isReturnPurchaseEntry) {
        DoubleSupplier generator = rateGenerator != null ? rateGenerator : () -> 0.0;
        List<StockBin> consumed = new ArrayList<>();
        double matchingRate = roundRate(outgoingRate);

        while (qty != 0) {
            if (bins.isEmpty()) {
                bins.add(new StockBin(0, generator.getAsDouble()));
            }

            int index = bins.size() - 1; // in cima alla pila
            if (isReturnPurchaseEntry) {
                // reso a fornitore: il mucchio più recente con quel costo
                for (int i = bins.size() - 1; i >= 0; i--) {
                    if (roundRate(bins.get(i).rate) == matchingRate) {
                        index = i;
                        break;
                    }
                }
            }

            StockBin bin = bins.get(index);
            if (qty >= bin.qty) {
                qty = roundOffIfNearZero(qty - bin.qty);
                consumed.add(bins.remove(index).copy());
                if (bins.isEmpty() && qty != 0) {
                    double rate = outgoingRate != 0 ? outgoingRate : bin.rate;
                    bins.add(new StockBin(-qty, rate));
                    consumed.add(new StockBin(qty, rate));
                    break;
                }
            } else {
                bin.qty = roundOffIfNearZero(bin.qty - qty);
                consumed.add(new StockBin(qty, bin.rate));
                qty = 0;
            }
        }
        return consumed;
    }
}
