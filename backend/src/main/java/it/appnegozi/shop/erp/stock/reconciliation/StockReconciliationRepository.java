package it.appnegozi.shop.erp.stock.reconciliation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** SQL degli inventari. */
@Repository
public class StockReconciliationRepository {

    private final JdbcClient jdbc;

    public StockReconciliationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<StockReconciliation> find(String name) {
        return jdbc.sql("""
                        select name, purpose, posting_date, posting_time, set_posting_time, set_warehouse,
                               difference_amount::float8, remarks, docstatus, owner
                        from stock_reconciliation where name = :n""")
                .param("n", name)
                .query((rs, i) -> new StockReconciliation(rs.getString(1), rs.getString(2),
                        rs.getObject(3, LocalDate.class), rs.getObject(4, LocalTime.class), rs.getBoolean(5),
                        rs.getString(6), rs.getDouble(7), rs.getString(8), rs.getInt(9), rs.getString(10),
                        details(name)))
                .optional();
    }

    public List<StockReconciliation.Detail> details(String parent) {
        return jdbc.sql("""
                        select name, idx, item_code, item_name, warehouse, qty::float8, valuation_rate::float8,
                               amount::float8, current_qty::float8, current_valuation_rate::float8,
                               current_amount::float8, quantity_difference::float8, amount_difference::float8,
                               batch_no, expiry_date, serial_no, current_serial_no
                        from stock_reconciliation_item where parent = :p order by idx""")
                .param("p", parent).query(StockReconciliation.Detail.class).list();
    }

    public record Summary(String name, String purpose, LocalDate postingDate, LocalTime postingTime,
                          double differenceAmount, int docstatus, int rows) {
    }

    public List<Summary> list(Integer docstatus, int limit) {
        return jdbc.sql("""
                        select r.name, r.purpose, r.posting_date, r.posting_time, r.difference_amount::float8, r.docstatus,
                               (select count(*)::int from stock_reconciliation_item d where d.parent = r.name) as rows
                        from stock_reconciliation r
                        where (cast(:status as int) is null or r.docstatus = :status)
                        order by r.posting_date desc, r.posting_time desc, r.creation desc limit :limit""")
                .param("status", docstatus).param("limit", limit).query(Summary.class).list();
    }

    public void save(StockReconciliation r, boolean isNew) {
        String sql = isNew ? """
                insert into stock_reconciliation (name, purpose, posting_date, posting_time, set_posting_time,
                    set_warehouse, difference_amount, remarks, docstatus, owner)
                values (:name, :purpose, :date, :time, :setTime, :wh, :diff, :remarks, :status, :owner)"""
                : """
                update stock_reconciliation set purpose = :purpose, posting_date = :date, posting_time = :time,
                    set_posting_time = :setTime, set_warehouse = :wh, difference_amount = :diff, remarks = :remarks,
                    docstatus = :status, modified = now()
                where name = :name""";
        jdbc.sql(sql).param("name", r.name()).param("purpose", r.purpose()).param("date", r.postingDate())
                .param("time", r.postingTime()).param("setTime", r.setPostingTime()).param("wh", r.setWarehouse())
                .param("diff", r.differenceAmount()).param("remarks", r.remarks()).param("status", r.docstatus())
                .param("owner", r.owner()).update();
        jdbc.sql("delete from stock_reconciliation_item where parent = :p").param("p", r.name()).update();
        for (StockReconciliation.Detail d : r.items()) {
            jdbc.sql("""
                            insert into stock_reconciliation_item (name, parent, idx, item_code, item_name, warehouse, qty,
                                valuation_rate, amount, current_qty, current_valuation_rate, current_amount,
                                quantity_difference, amount_difference, batch_no, expiry_date, serial_no, current_serial_no)
                            values (:name, :parent, :idx, :item, :itemName, :wh, :qty, :rate, :amount, :cqty, :crate,
                                :camount, :qdiff, :adiff, :batch, :expiry, :serial, :cserial)""")
                    .param("name", d.name()).param("parent", r.name()).param("idx", d.idx())
                    .param("item", d.itemCode()).param("itemName", d.itemName()).param("wh", d.warehouse())
                    .param("qty", d.qty()).param("rate", d.valuationRate()).param("amount", d.amount())
                    .param("cqty", d.currentQty()).param("crate", d.currentValuationRate())
                    .param("camount", d.currentAmount()).param("qdiff", d.quantityDifference())
                    .param("adiff", d.amountDifference())
                    .param("batch", d.batchNo()).param("expiry", d.expiryDate()).param("serial", d.serialNo())
                    .param("cserial", d.currentSerialNo())
                    .update();
        }
    }

    public void setDocstatus(String name, int status) {
        jdbc.sql("update stock_reconciliation set docstatus = :s, modified = now() where name = :n")
                .param("s", status).param("n", name).update();
    }

    public void delete(String name) {
        jdbc.sql("delete from stock_reconciliation where name = :n").param("n", name).update();
    }

    /** {@code set_total_qty_and_amount} dopo un ricalcolo: valori "prima dell'inventario" aggiornati. */
    public void updateCurrent(UUID detail, double currentQty, double currentRate, double currentAmount) {
        jdbc.sql("""
                        update stock_reconciliation_item set current_qty = :q, current_valuation_rate = :r,
                            current_amount = :a, quantity_difference = coalesce(qty, 0) - :q,
                            amount_difference = amount - :a
                        where name = :d""")
                .param("q", currentQty).param("r", currentRate).param("a", currentAmount).param("d", detail).update();
        jdbc.sql("""
                        update stock_reconciliation r set difference_amount =
                            (select coalesce(sum(amount_difference), 0) from stock_reconciliation_item where parent = r.name)
                        where r.name = (select parent from stock_reconciliation_item where name = :d)""")
                .param("d", detail).update();
    }

    public boolean hasLedgerEntries(String item, String warehouse) {
        return jdbc.sql("select exists (select 1 from stock_ledger_entry where item_code = :i and warehouse = :w"
                        + " and not is_cancelled)")
                .param("i", item).param("w", warehouse).query(Boolean.class).single();
    }
}
