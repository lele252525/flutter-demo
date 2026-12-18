package it.appnegozi.shop.erp.buying;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Arrotondamenti degli acquisti: "metà verso l'alto", importi a 2 decimali. */
public final class Money {

    private Money() {
    }

    public static double round(double value, int scale) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    /** Importi in euro. */
    public static double eur(double value) {
        return round(value, 2);
    }

    /** Quantità. */
    public static double qty(double value) {
        return round(value, 3);
    }

    /** Prezzi unitari. */
    public static double rate(double value) {
        return round(value, 6);
    }

    /** IVA di un imponibile, arrotondata come in fattura. */
    public static double vat(double taxable, double ratePct) {
        return eur(taxable * ratePct / 100);
    }
}
