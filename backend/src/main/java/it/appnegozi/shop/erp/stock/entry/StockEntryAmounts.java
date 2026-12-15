/*
 * Tradotto da ERPNext (erpnext/stock/stock_ledger.py: update_rate_on_stock_entry,
 * recalculate_amounts_in_stock_entry; erpnext/stock/doctype/stock_entry/stock_entry.py:
 * calculate_rate_and_amount, update_valuation_rate, set_total_incoming_outgoing_value,
 * set_total_amount). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java, senza costi aggiuntivi.
 */
package it.appnegozi.shop.erp.stock.entry;

import it.appnegozi.shop.erp.stock.ledger.StockLedger;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerEntry;
import it.appnegozi.shop.erp.stock.ledger.VoucherRateUpdater;
import org.springframework.stereotype.Component;

import java.util.List;

import static it.appnegozi.shop.erp.core.Flt.CURRENCY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;

/**
 * Dopo il ricalcolo del registro, il costo vero delle righe in uscita è
 * |differenza di valore| / |quantità|: si riscrive sul movimento e si
 * ricalcolano importi e totali.
 */
@Component
public class StockEntryAmounts implements VoucherRateUpdater {

    private final StockEntryRepository repository;

    public StockEntryAmounts(StockEntryRepository repository) {
        this.repository = repository;
    }

    @Override
    public String voucherType() {
        return StockLedger.STOCK_ENTRY;
    }

    @Override
    public void afterRepost(StockLedgerEntry sle, double previousQty, double previousRate) {
        if (sle.actualQty >= 0 || sle.voucherDetailNo == null) {
            return;
        }
        double outgoingRate = Math.abs(sle.stockValueDifference) / Math.abs(sle.actualQty);
        for (StockEntry.Detail d : repository.details(sle.voucherNo)) {
            if (d.name().equals(sle.voucherDetailNo)) {
                double basicAmount = flt(d.transferQty() * outgoingRate, CURRENCY_PRECISION);
                repository.updateDetailRate(d.name(), outgoingRate, basicAmount, outgoingRate, basicAmount);
            }
        }
        recalculateTotals(sle.voucherNo);
    }

    /** Totali: entrate = righe con destinazione, uscite = righe con origine. */
    void recalculateTotals(String name) {
        List<StockEntry.Detail> details = repository.details(name);
        double in = 0;
        double out = 0;
        double total = 0;
        for (StockEntry.Detail d : details) {
            if (d.tWarehouse() != null) in += d.amount();
            if (d.sWarehouse() != null) out += d.amount();
            total += d.amount();
        }
        repository.updateTotals(name, flt(in, CURRENCY_PRECISION), flt(out, CURRENCY_PRECISION), flt(total, CURRENCY_PRECISION));
    }
}
