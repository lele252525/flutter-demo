/*
 * Ispirato ai report di ERPNext erpnext/stock/report/stock_balance e
 * erpnext/stock/report/stock_ledger. Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: tradotti in Java/SQL in forma ridotta (niente lotti, dimensioni, valuta, aziende).
 */
package it.appnegozi.shop.erp.stock.report;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Report di magazzino: giacenze e registro dei movimenti. */
@Service
public class StockReports {

    public record BalanceRow(String itemCode, String itemName, String itemGroup, String warehouse, String stockUom,
                             double balQty, double valRate, double balVal) {
    }

    public record LedgerRow(LocalDate postingDate, LocalTime postingTime, String itemCode, String itemName,
                            String warehouse, double actualQty, double qtyAfterTransaction, double incomingRate,
                            double valuationRate, double stockValue, double stockValueDifference,
                            String voucherType, String voucherNo) {
    }

    private final JdbcClient jdbc;

    public StockReports(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Giacenze alla fine del giorno indicato (oggi se null): per ogni articolo e magazzino,
     * il saldo dell'ultima voce del registro. Il magazzino può essere un gruppo: valgono
     * anche i magazzini sotto di lui; lo stesso per il gruppo articolo.
     */
    public List<BalanceRow> stockBalance(LocalDate date, String warehouse, String itemGroup, String itemCode,
                                         boolean includeZero) {
        return jdbc.sql("""
                        select i.item_code, i.item_name, i.item_group, last.warehouse, i.stock_uom,
                               last.qty_after_transaction::float8 as bal_qty, last.valuation_rate::float8 as val_rate,
                               last.stock_value::float8 as bal_val
                        from (
                            select distinct on (item_code, warehouse) item_code, warehouse, qty_after_transaction,
                                   valuation_rate, stock_value
                            from stock_ledger_entry
                            where not is_cancelled and posting_date <= :date
                            order by item_code, warehouse, posting_datetime desc, creation desc
                        ) last
                        join item i on i.name = last.item_code
                        where (cast(:wh as text) is null or last.warehouse in (
                                 select c.name from warehouse c, warehouse p
                                 where p.name = :wh and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (cast(:grp as text) is null or i.item_group in (
                                 select c.name from item_group c, item_group p
                                 where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (cast(:item as text) is null or i.name = :item)
                          and (:zero or last.qty_after_transaction <> 0 or last.stock_value <> 0)
                        order by lower(i.item_name), last.warehouse""")
                .param("date", date != null ? date : LocalDate.now())
                .param("wh", blankToNull(warehouse)).param("grp", blankToNull(itemGroup))
                .param("item", blankToNull(itemCode)).param("zero", includeZero)
                .query(BalanceRow.class).list();
    }

    /** Registro di magazzino tra due date, con il saldo dopo ogni voce. */
    public List<LedgerRow> stockLedger(LocalDate from, LocalDate to, String itemCode, String warehouse, int limit) {
        return jdbc.sql("""
                        select sle.posting_date, sle.posting_time, sle.item_code, i.item_name, sle.warehouse,
                               sle.actual_qty::float8, sle.qty_after_transaction::float8, sle.incoming_rate::float8,
                               sle.valuation_rate::float8, sle.stock_value::float8, sle.stock_value_difference::float8,
                               sle.voucher_type, sle.voucher_no
                        from stock_ledger_entry sle join item i on i.name = sle.item_code
                        where not sle.is_cancelled
                          and (cast(:from as date) is null or sle.posting_date >= :from)
                          and (cast(:to as date) is null or sle.posting_date <= :to)
                          and (cast(:item as text) is null or sle.item_code = :item)
                          and (cast(:wh as text) is null or sle.warehouse in (
                                 select c.name from warehouse c, warehouse p
                                 where p.name = :wh and c.lft >= p.lft and c.rgt <= p.rgt))
                        order by sle.posting_datetime desc, sle.creation desc
                        limit :limit""")
                .param("from", from).param("to", to).param("item", blankToNull(itemCode))
                .param("wh", blankToNull(warehouse)).param("limit", Math.min(Math.max(limit, 1), 2000))
                .query(LedgerRow.class).list();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
