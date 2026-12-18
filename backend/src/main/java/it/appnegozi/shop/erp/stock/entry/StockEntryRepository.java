package it.appnegozi.shop.erp.stock.entry;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** SQL dei movimenti di magazzino (testata e righe). */
@Repository
public class StockEntryRepository {

    private static final String HEADER = """
            name, stock_entry_type, purpose, posting_date, posting_time, set_posting_time, from_warehouse, to_warehouse,
            remarks, total_incoming_value::float8, total_outgoing_value::float8, value_difference::float8,
            total_amount::float8, docstatus, owner""";

    private static final String DETAIL = """
            name, idx, item_code, item_name, s_warehouse, t_warehouse, qty::float8, uom, stock_uom,
            conversion_factor::float8, transfer_qty::float8, basic_rate::float8, basic_amount::float8,
            valuation_rate::float8, amount::float8, allow_zero_valuation_rate, barcode, batch_no, expiry_date,
            serial_no""";

    private final JdbcClient jdbc;

    public StockEntryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<StockEntry> find(String name) {
        return jdbc.sql("select " + HEADER + " from stock_entry where name = :n").param("n", name)
                .query((rs, i) -> new StockEntry(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getObject(4, LocalDate.class), rs.getObject(5, java.time.LocalTime.class), rs.getBoolean(6),
                        rs.getString(7), rs.getString(8), rs.getString(9), rs.getDouble(10), rs.getDouble(11),
                        rs.getDouble(12), rs.getDouble(13), rs.getInt(14), rs.getString(15), details(name)))
                .optional();
    }

    public List<StockEntry.Detail> details(String parent) {
        return jdbc.sql("select " + DETAIL + " from stock_entry_detail where parent = :p order by idx")
                .param("p", parent).query(StockEntry.Detail.class).list();
    }

    /** Riga di elenco. */
    public record Summary(String name, String purpose, LocalDate postingDate, java.time.LocalTime postingTime,
                          String fromWarehouse, String toWarehouse, double totalAmount, int docstatus, int rows,
                          String firstItem) {
    }

    public List<Summary> list(String purpose, Integer docstatus, String itemCode, int limit) {
        return jdbc.sql("""
                        select se.name, se.purpose, se.posting_date, se.posting_time, se.from_warehouse, se.to_warehouse,
                               se.total_amount::float8, se.docstatus,
                               (select count(*)::int from stock_entry_detail d where d.parent = se.name) as rows,
                               (select d.item_name from stock_entry_detail d where d.parent = se.name order by idx limit 1)
                                   as first_item
                        from stock_entry se
                        where (cast(:purpose as text) is null or se.purpose = :purpose)
                          and (cast(:status as int) is null or se.docstatus = :status)
                          and (cast(:item as text) is null or exists (
                               select 1 from stock_entry_detail d where d.parent = se.name and d.item_code = :item))
                        order by se.posting_date desc, se.posting_time desc, se.creation desc
                        limit :limit""")
                .param("purpose", purpose).param("status", docstatus).param("item", itemCode).param("limit", limit)
                .query(Summary.class).list();
    }

    public void save(StockEntry e, boolean isNew) {
        String sql = isNew ? """
                insert into stock_entry (name, stock_entry_type, purpose, posting_date, posting_time, set_posting_time,
                    from_warehouse, to_warehouse, remarks, total_incoming_value, total_outgoing_value, value_difference,
                    total_amount, docstatus, owner)
                values (:name, :type, :purpose, :date, :time, :setTime, :from, :to, :remarks, :in, :out, :diff,
                    :total, :status, :owner)"""
                : """
                update stock_entry set stock_entry_type = :type, purpose = :purpose, posting_date = :date,
                    posting_time = :time, set_posting_time = :setTime, from_warehouse = :from, to_warehouse = :to,
                    remarks = :remarks, total_incoming_value = :in, total_outgoing_value = :out,
                    value_difference = :diff, total_amount = :total, docstatus = :status, modified = now()
                where name = :name""";
        jdbc.sql(sql)
                .param("name", e.name()).param("type", e.stockEntryType()).param("purpose", e.purpose())
                .param("date", e.postingDate()).param("time", e.postingTime()).param("setTime", e.setPostingTime())
                .param("from", e.fromWarehouse()).param("to", e.toWarehouse()).param("remarks", e.remarks())
                .param("in", e.totalIncomingValue()).param("out", e.totalOutgoingValue())
                .param("diff", e.valueDifference()).param("total", e.totalAmount()).param("status", e.docstatus())
                .param("owner", e.owner())
                .update();
        jdbc.sql("delete from stock_entry_detail where parent = :p").param("p", e.name()).update();
        for (StockEntry.Detail d : e.items()) {
            jdbc.sql("""
                            insert into stock_entry_detail (name, parent, idx, item_code, item_name, s_warehouse, t_warehouse,
                                qty, uom, stock_uom, conversion_factor, transfer_qty, basic_rate, basic_amount,
                                valuation_rate, amount, allow_zero_valuation_rate, barcode, batch_no, expiry_date, serial_no)
                            values (:name, :parent, :idx, :item, :itemName, :s, :t, :qty, :uom, :stockUom, :cf, :tq,
                                :rate, :basicAmount, :valuation, :amount, :zero, :barcode, :batch, :expiry, :serial)""")
                    .param("name", d.name()).param("parent", e.name()).param("idx", d.idx())
                    .param("item", d.itemCode()).param("itemName", d.itemName()).param("s", d.sWarehouse())
                    .param("t", d.tWarehouse()).param("qty", d.qty()).param("uom", d.uom())
                    .param("stockUom", d.stockUom()).param("cf", d.conversionFactor()).param("tq", d.transferQty())
                    .param("rate", d.basicRate()).param("basicAmount", d.basicAmount())
                    .param("valuation", d.valuationRate()).param("amount", d.amount())
                    .param("zero", d.allowZeroValuationRate()).param("barcode", d.barcode())
                    .param("batch", d.batchNo()).param("expiry", d.expiryDate()).param("serial", d.serialNo())
                    .update();
        }
    }

    public void setDocstatus(String name, int docstatus) {
        jdbc.sql("update stock_entry set docstatus = :s, modified = now() where name = :n")
                .param("s", docstatus).param("n", name).update();
    }

    public void delete(String name) {
        jdbc.sql("delete from stock_entry where name = :n").param("n", name).update();
    }

    /** Aggiorna costo e importi di una riga (dopo il ricalcolo del registro). */
    public void updateDetailRate(java.util.UUID detail, double basicRate, double basicAmount, double valuationRate,
                                 double amount) {
        jdbc.sql("update stock_entry_detail set basic_rate = :r, basic_amount = :ba, valuation_rate = :v, amount = :a"
                        + " where name = :n")
                .param("r", basicRate).param("ba", basicAmount).param("v", valuationRate).param("a", amount)
                .param("n", detail).update();
    }

    public void updateTotals(String name, double in, double out, double total) {
        jdbc.sql("update stock_entry set total_incoming_value = :in, total_outgoing_value = :out,"
                        + " value_difference = :diff, total_amount = :total where name = :n")
                .param("in", in).param("out", out).param("diff", in - out).param("total", total).param("n", name)
                .update();
    }

    /** Movimento di produzione: ordine di origine, lavorazioni e riga del prodotto finito. */
    public void setManufacture(String name, String workOrder, double additionalCost) {
        jdbc.sql("update stock_entry set work_order = :wo, additional_cost = :cost where name = :n")
                .param("wo", workOrder).param("cost", additionalCost).param("n", name).update();
        jdbc.sql("update stock_entry_detail set is_finished_item = (t_warehouse is not null) where parent = :n")
                .param("n", name).update();
    }

    /** Carico (o scarico di un reso) nato da un ricevimento merce. */
    public void setPurchaseReceipt(String name, String purchaseReceipt) {
        jdbc.sql("update stock_entry set purchase_receipt = :pr where name = :n")
                .param("pr", purchaseReceipt).param("n", name).update();
    }

    /** Collega il movimento al DDT o alla fattura accompagnatoria che lo ha generato. */
    public void setSalesDocument(String name, String deliveryNote, String salesInvoice) {
        jdbc.sql("update stock_entry set delivery_note = :dn, sales_invoice = :si where name = :n")
                .param("dn", deliveryNote).param("si", salesInvoice).param("n", name).update();
    }

    /** Il DDT o la fattura (DDT-2026-00001, FT-2026-00001) da cui è nato il movimento, se c'è. */
    public Optional<String> salesDocumentOf(String name) {
        return jdbc.sql("""
                        select coalesce(delivery_note, sales_invoice)
                        from stock_entry where name = :n and (delivery_note is not null or sales_invoice is not null)""")
                .param("n", name).query(String.class).optional();
    }

    /** Il ricevimento merce da cui è nato il movimento, se c'è. */
    public Optional<String> purchaseReceiptOf(String name) {
        return jdbc.sql("select purchase_receipt from stock_entry where name = :n and purchase_receipt is not null")
                .param("n", name).query(String.class).optional();
    }

    /** Valore con cui una riga è entrata in magazzino secondo il registro. */
    public double incomingValue(String name, java.util.UUID detail) {
        return jdbc.sql("""
                        select coalesce(sum(stock_value_difference), 0)::float8 from stock_ledger_entry
                        where voucher_type = 'Stock Entry' and voucher_no = :n and voucher_detail_no = :d
                          and actual_qty > 0 and not is_cancelled""")
                .param("n", name).param("d", detail).query(Double.class).single();
    }

    public Optional<String> parentOf(java.util.UUID detail) {
        return jdbc.sql("select parent from stock_entry_detail where name = :d").param("d", detail)
                .query(String.class).optional();
    }
}
