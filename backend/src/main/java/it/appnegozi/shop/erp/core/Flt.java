/*
 * Tradotto da Frappe Framework (frappe/utils/data.py: flt, rounded), usato da ERPNext.
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * I numeri di ERPNext: {@code flt(valore, precisione)} arrotonda un decimale.
 * Come in Frappe i calcoli di magazzino usano numeri in virgola mobile
 * (double) e vengono arrotondati quando si salvano.
 */
public final class Flt {

    /** Precisione delle quantità (Frappe: float_precision = 3 per le quantità di magazzino). */
    public static final int QTY_PRECISION = 3;
    /** Precisione degli importi (currency_precision). */
    public static final int CURRENCY_PRECISION = 2;
    /** Precisione dei costi unitari (come la colonna Currency con 9 decimali per i valori di magazzino). */
    public static final int RATE_PRECISION = 9;

    private Flt() {
    }

    /** {@code flt(x)}: null diventa 0. */
    public static double flt(Double value) {
        return value == null ? 0.0 : value;
    }

    /** {@code flt(x, precision)} con l'arrotondamento predefinito di Frappe (Banker's Rounding: metà al pari). */
    public static double flt(double value, int precision) {
        return round(value, precision, RoundingMode.HALF_EVEN);
    }

    /** {@code flt(x, precision, rounding_method="Commercial Rounding")}: metà verso l'alto. */
    public static double commercial(double value, int precision) {
        return round(value, precision, RoundingMode.HALF_UP);
    }

    private static double round(double value, int precision, RoundingMode mode) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        return BigDecimal.valueOf(value).setScale(precision, mode).doubleValue();
    }
}
