package it.appnegozi.shop.erp.manufacturing;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Arrotondamenti della distinta: sempre "metà verso l'alto", come nell'MVP. */
final class Calc {

    private Calc() {
    }

    static double round(double value, int scale) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    /** Importi in euro. */
    static double money(double value) {
        return round(value, 2);
    }

    /** Quantità e costi unitari. */
    static double qty(double value) {
        return round(value, 4);
    }
}
