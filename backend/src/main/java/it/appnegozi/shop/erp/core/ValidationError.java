/*
 * Tradotto da Frappe Framework (frappe.throw / frappe.ValidationError), usato da ERPNext.
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.core;

/**
 * Regola del gestionale non rispettata (in ERPNext {@code frappe.throw(...)}):
 * l'operazione viene annullata e il messaggio mostrato al commerciante.
 * Diventa una risposta 422 con codice {@code VALIDATION_ERROR}.
 */
public class ValidationError extends RuntimeException {

    public ValidationError(String message) {
        super(message);
    }
}
