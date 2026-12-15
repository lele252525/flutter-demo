/*
 * Tradotto da Frappe Framework (frappe.DoesNotExistError), usato da ERPNext.
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.core;

/** Il documento cercato non esiste (es. "Articolo ABC non trovato"). Diventa una risposta 404. */
public class DocumentNotFound extends RuntimeException {

    public DocumentNotFound(String doctype, String name) {
        super(doctype + " " + name + " non trovato");
    }
}
