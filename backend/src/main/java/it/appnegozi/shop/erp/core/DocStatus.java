/*
 * Tradotto da Frappe Framework (frappe/model/docstatus.py), usato da ERPNext.
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.core;

/**
 * Stato di un documento, come in ERPNext:
 * <ul>
 *   <li>{@link #DRAFT} (0) bozza: si può modificare, non ha effetti;</li>
 *   <li>{@link #SUBMITTED} (1) confermato: ha prodotto i suoi effetti (es. movimenti di magazzino), non si modifica più;</li>
 *   <li>{@link #CANCELLED} (2) annullato: i suoi effetti sono stati stornati.</li>
 * </ul>
 */
public enum DocStatus {
    DRAFT(0),
    SUBMITTED(1),
    CANCELLED(2);

    private final int value;

    DocStatus(int value) {
        this.value = value;
    }

    /** Il numero salvato nella colonna {@code docstatus}. */
    public int value() {
        return value;
    }

    public static DocStatus of(int value) {
        return switch (value) {
            case 0 -> DRAFT;
            case 1 -> SUBMITTED;
            case 2 -> CANCELLED;
            default -> throw new IllegalArgumentException("docstatus non valido: " + value);
        };
    }
}
