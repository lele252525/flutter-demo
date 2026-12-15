/*
 * Tradotto da ERPNext (erpnext/stock/stock_ledger.py: NegativeStockError, raise_exceptions).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java, messaggi in italiano.
 */
package it.appnegozi.shop.erp.stock.ledger;

import it.appnegozi.shop.erp.core.ValidationError;

/** Merce insufficiente: la giacenza andrebbe sotto zero. */
public class NegativeStockError extends ValidationError {

    public NegativeStockError(String message) {
        super(message);
    }
}
