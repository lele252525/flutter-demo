/*
 * Tradotto da ERPNext (erpnext/stock/stock_ledger.py: update_rate_on_stock_reconciliation;
 * erpnext/stock/doctype/stock_reconciliation/stock_reconciliation.py: recalculate_current_qty).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.stock.reconciliation;

import it.appnegozi.shop.erp.stock.ledger.StockLedger;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerEntry;
import it.appnegozi.shop.erp.stock.ledger.VoucherRateUpdater;
import org.springframework.stereotype.Component;

import static it.appnegozi.shop.erp.core.Flt.CURRENCY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;

/**
 * Se un movimento retrodatato cambia il saldo prima di un inventario, le
 * colonne "prima dell'inventario" e le differenze vengono riallineate.
 */
@Component
public class StockReconciliationAmounts implements VoucherRateUpdater {

    private final StockReconciliationRepository repository;

    public StockReconciliationAmounts(StockReconciliationRepository repository) {
        this.repository = repository;
    }

    @Override
    public String voucherType() {
        return StockLedger.STOCK_RECONCILIATION;
    }

    @Override
    public void afterRepost(StockLedgerEntry sle, double previousQty, double previousRate) {
        // le righe di lotti e seriali registrano differenze: i loro valori "prima" li calcola il documento
        if (sle.voucherDetailNo != null && sle.batchNo == null && (sle.serialNos == null || sle.serialNos.isEmpty())) {
            repository.updateCurrent(sle.voucherDetailNo, previousQty, previousRate,
                    flt(previousQty * previousRate, CURRENCY_PRECISION));
        }
    }
}
