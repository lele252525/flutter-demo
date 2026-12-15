/*
 * Tradotto da ERPNext (erpnext/stock/stock_ledger.py: update_outgoing_rate_on_transaction,
 * update_rate_on_stock_entry, update_rate_on_stock_reconciliation).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: interfaccia Java implementata dai documenti.
 */
package it.appnegozi.shop.erp.stock.ledger;

/**
 * Dopo il ricalcolo di una voce, il documento che l'ha generata aggiorna i
 * suoi costi (es. il costo delle righe in uscita di un movimento). Ogni tipo
 * di documento ha il suo; il registro li trova da {@link #voucherType()}.
 */
public interface VoucherRateUpdater {

    /** "Stock Entry", "Stock Reconciliation", ... */
    String voucherType();

    /**
     * @param sle           la voce appena ricalcolata
     * @param previousQty   saldo prima della voce
     * @param previousRate  costo unitario prima della voce
     */
    void afterRepost(StockLedgerEntry sle, double previousQty, double previousRate);
}
