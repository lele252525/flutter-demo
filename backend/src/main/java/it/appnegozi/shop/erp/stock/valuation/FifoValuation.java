/*
 * Tradotto da ERPNext (erpnext/stock/valuation.py: FIFOValuation).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.stock.valuation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * FIFO (primo entrato, primo uscito): la merce che esce è quella entrata per
 * prima. La coda è una lista di mucchi [quantità, costo]; i nuovi in fondo.
 */
public final class FifoValuation extends BinWiseValuation {

    public FifoValuation(List<StockBin> state) {
        super(state);
    }

    @Override
    public void addStock(double qty, double rate) {
        appendStock(qty, rate);
    }

    @Override
    public List<StockBin> removeStock(double qty, double outgoingRate, DoubleSupplier rateGenerator,
                                      boolean isReturnPurchaseEntry) {
        DoubleSupplier generator = rateGenerator != null ? rateGenerator : () -> 0.0;
        List<StockBin> consumed = new ArrayList<>();
        double matchingRate = roundRate(outgoingRate);

        while (qty != 0) {
            if (bins.isEmpty()) {
                // coda vuota: si usa il costo fornito da fuori
                bins.add(new StockBin(0, generator.getAsDouble()));
            }

            int index = 0;
            if (outgoingRate > 0 || isReturnPurchaseEntry) {
                // si cerca il mucchio con il costo indicato; se non c'è, FIFO normale
                for (int i = 0; i < bins.size(); i++) {
                    if (roundRate(bins.get(i).rate) == matchingRate) {
                        index = i;
                        break;
                    }
                }
            }

            StockBin bin = bins.get(index);
            if (qty >= bin.qty) {
                // il mucchio si esaurisce
                qty = roundOffIfNearZero(qty - bin.qty);
                consumed.add(bins.remove(index).copy());
                if (bins.isEmpty() && qty != 0) {
                    // merce finita ma ne serve ancora: giacenza negativa, resta come mucchio negativo
                    double rate = outgoingRate != 0 ? outgoingRate : bin.rate;
                    bins.add(new StockBin(-qty, rate));
                    consumed.add(new StockBin(qty, rate));
                    break;
                }
            } else {
                // basta una parte del mucchio
                bin.qty = roundOffIfNearZero(bin.qty - qty);
                consumed.add(new StockBin(qty, bin.rate));
                qty = 0;
            }
        }
        return consumed;
    }
}
