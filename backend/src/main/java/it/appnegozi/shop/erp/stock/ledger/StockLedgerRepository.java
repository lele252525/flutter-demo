/*
 * Le query del registro di magazzino, tradotte da ERPNext (erpnext/stock/stock_ledger.py:
 * get_previous_sle_of_current_voucher, get_previous_sle, get_stock_ledger_entries,
 * get_valuation_rate, set_as_cancel; erpnext/stock/doctype/bin/bin.py).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: SQL PostgreSQL con JdbcClient.
 */
package it.appnegozi.shop.erp.stock.ledger;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** SQL del registro di magazzino e delle giacenze (Bin). */
@Repository
public class StockLedgerRepository {

    private static final String COLUMNS = """
            name, item_code, warehouse, posting_date, posting_time, voucher_type, voucher_no, voucher_detail_no,
            actual_qty, qty_after_transaction, incoming_rate, outgoing_rate, valuation_rate, stock_value,
            stock_value_difference, stock_queue::text, stock_uom, recalculate_rate, is_cancelled, creation,
            batch_no, array_to_string(serial_nos, E'\n') as serial_nos""";

    /** Ordine del registro: data e ora del documento, poi ordine di scrittura. */
    private static final String ORDER = " order by posting_datetime, creation";
    private static final String ORDER_DESC = " order by posting_datetime desc, creation desc";

    private final JdbcClient jdbc;

    public StockLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Dati dell'articolo che servono al registro. */
    public record LedgerItem(String name, String itemName, String stockUom, boolean isStockItem,
                             String valuationMethod, double valuationRate, double standardRate,
                             boolean allowNegativeStock) {
    }

    public Optional<LedgerItem> item(String itemCode) {
        return jdbc.sql("""
                        select name, item_name, stock_uom, is_stock_item, valuation_method,
                               valuation_rate, standard_rate, allow_negative_stock
                        from item where name = :item""")
                .param("item", itemCode)
                .query((rs, n) -> new LedgerItem(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getBoolean(4), rs.getString(5), rs.getDouble(6), rs.getDouble(7), rs.getBoolean(8)))
                .optional();
    }

    public StockLedgerEntry insert(StockLedgerEntry sle) {
        var saved = jdbc.sql("""
                        insert into stock_ledger_entry (item_code, warehouse, posting_date, posting_time, posting_datetime,
                            voucher_type, voucher_no, voucher_detail_no, actual_qty, qty_after_transaction,
                            incoming_rate, outgoing_rate, valuation_rate, stock_value, stock_value_difference,
                            stock_queue, stock_uom, recalculate_rate, is_cancelled, batch_no, serial_nos)
                        values (:item, :warehouse, :date, :time, :datetime, :vtype, :vno, :vdetail, :qty, :qtyAfter,
                            :incoming, :outgoing, :valuation, :value, :svd, cast(:queue as jsonb), :uom,
                            :recalculate, :cancelled, :batch, string_to_array(cast(:serials as text), E'\n'))
                        returning name, creation""")
                .param("item", sle.itemCode)
                .param("warehouse", sle.warehouse)
                .param("date", sle.postingDate)
                .param("time", sle.postingTime)
                .param("datetime", sle.postingDatetime())
                .param("vtype", sle.voucherType)
                .param("vno", sle.voucherNo)
                .param("vdetail", sle.voucherDetailNo)
                .param("qty", sle.actualQty)
                .param("qtyAfter", sle.qtyAfterTransaction)
                .param("incoming", sle.incomingRate)
                .param("outgoing", sle.outgoingRate)
                .param("valuation", sle.valuationRate)
                .param("value", sle.stockValue)
                .param("svd", sle.stockValueDifference)
                .param("queue", sle.stockQueue)
                .param("uom", sle.stockUom)
                .param("recalculate", sle.recalculateRate)
                .param("cancelled", sle.isCancelled)
                .param("batch", sle.batchNo)
                .param("serials", sle.serialNos == null || sle.serialNos.isEmpty() ? null : String.join("\n", sle.serialNos))
                .query((rs, n) -> {
                    sle.name = rs.getObject(1, UUID.class);
                    sle.creation = rs.getObject(2, OffsetDateTime.class);
                    return sle;
                })
                .single();
        return saved;
    }

    /** Le voci attive di un documento, nell'ordine in cui sono state scritte. */
    public List<StockLedgerEntry> activeEntriesOf(String voucherType, String voucherNo) {
        return jdbc.sql("select " + COLUMNS + " from stock_ledger_entry where voucher_type = :t and voucher_no = :n"
                        + " and not is_cancelled order by creation")
                .param("t", voucherType).param("n", voucherNo)
                .query(MAPPER).list();
    }

    /** {@code set_as_cancel}: le voci del documento non contano più. */
    public void markCancelled(String voucherType, String voucherNo) {
        jdbc.sql("update stock_ledger_entry set is_cancelled = true where voucher_type = :t and voucher_no = :n"
                        + " and not is_cancelled")
                .param("t", voucherType).param("n", voucherNo).update();
    }

    /**
     * {@code get_previous_sle_of_current_voucher}: l'ultima voce attiva PRIMA del punto indicato
     * (a parità di data e ora decide l'ordine di scrittura).
     */
    public Optional<StockLedgerEntry> previous(String item, String warehouse, LocalDateTime at, OffsetDateTime creation) {
        return jdbc.sql("select " + COLUMNS + " from stock_ledger_entry"
                        + " where item_code = :item and warehouse = :wh and not is_cancelled"
                        + " and (posting_datetime < :at or (posting_datetime = :at and creation < :creation))"
                        + ORDER_DESC + " limit 1")
                .param("item", item).param("wh", warehouse).param("at", at).param("creation", creation)
                .query(MAPPER).optional();
    }

    /** {@code get_previous_sle}: l'ultima voce attiva fino al momento indicato compreso (saldo a una data). */
    public Optional<StockLedgerEntry> lastOnOrBefore(String item, String warehouse, LocalDateTime at) {
        return jdbc.sql("select " + COLUMNS + " from stock_ledger_entry"
                        + " where item_code = :item and warehouse = :wh and not is_cancelled and posting_datetime <= :at"
                        + ORDER_DESC + " limit 1")
                .param("item", item).param("wh", warehouse).param("at", at)
                .query(MAPPER).optional();
    }

    /** Le voci attive dal punto indicato in poi (lui compreso), da ricalcolare. */
    public List<StockLedgerEntry> fromPoint(String item, String warehouse, LocalDateTime at, OffsetDateTime creation) {
        return jdbc.sql("select " + COLUMNS + " from stock_ledger_entry"
                        + " where item_code = :item and warehouse = :wh and not is_cancelled"
                        + " and (posting_datetime > :at or (posting_datetime = :at and creation >= :creation))"
                        + ORDER)
                .param("item", item).param("wh", warehouse).param("at", at).param("creation", creation)
                .query(MAPPER).list();
    }

    /** {@code update_sle_valuation_fields}: riscrive solo i valori ricalcolati, mai una voce annullata. */
    public void updateValuation(StockLedgerEntry sle) {
        jdbc.sql("""
                        update stock_ledger_entry set incoming_rate = :incoming, outgoing_rate = :outgoing,
                            valuation_rate = :valuation, qty_after_transaction = :qtyAfter, stock_value = :value,
                            stock_value_difference = :svd, stock_queue = cast(:queue as jsonb)
                        where name = :name and not is_cancelled""")
                .param("incoming", sle.incomingRate)
                .param("outgoing", sle.outgoingRate)
                .param("valuation", sle.valuationRate)
                .param("qtyAfter", sle.qtyAfterTransaction)
                .param("value", sle.stockValue)
                .param("svd", sle.stockValueDifference)
                .param("queue", sle.stockQueue)
                .param("name", sle.name)
                .update();
    }

    /** La gamba in uscita (o in entrata) di un trasferimento, dalla riga del documento. */
    public Optional<StockLedgerEntry> transferLeg(UUID voucherDetailNo, boolean outward) {
        return jdbc.sql("select " + COLUMNS + " from stock_ledger_entry where voucher_detail_no = :d"
                        + " and not is_cancelled and actual_qty " + (outward ? "< 0" : "> 0") + " limit 1")
                .param("d", voucherDetailNo)
                .query(MAPPER).optional();
    }

    /**
     * {@code get_valuation_rate}, prima parte: il costo dell'ultima voce precedente dello stesso
     * articolo e magazzino, escluso il documento corrente.
     */
    public Optional<Double> lastValuationRate(String item, String warehouse, String voucherType, String voucherNo,
                                              LocalDateTime at, OffsetDateTime creation) {
        return jdbc.sql("select valuation_rate from stock_ledger_entry"
                        + " where item_code = :item and warehouse = :wh and valuation_rate >= 0 and not is_cancelled"
                        + " and not (voucher_type = :vtype and voucher_no = :vno)"
                        + " and (posting_datetime < :at or (posting_datetime = :at and creation < :creation))"
                        + ORDER_DESC + " limit 1")
                .param("item", item).param("wh", warehouse).param("vtype", voucherType).param("vno", voucherNo)
                .param("at", at).param("creation", creation != null ? creation : OffsetDateTime.now().plusYears(100))
                .query(Double.class).optional();
    }

    /** {@code get_buying_price_per_stock_uom}: prezzo del listino di acquisto nell'unità di magazzino. */
    public Optional<Double> buyingPricePerStockUom(String item, LocalDate on) {
        return jdbc.sql("""
                        select ip.price_list_rate / coalesce(ucd.conversion_factor, 1)
                        from item_price ip
                        join price_list pl on pl.name = ip.price_list and pl.enabled
                        join item i on i.name = ip.item_code
                        left join uom_conversion_detail ucd on ucd.parent = ip.item_code and ucd.uom = ip.uom
                        where ip.item_code = :item and ip.buying
                          and (ip.valid_from is null or ip.valid_from <= :on)
                          and (ip.valid_upto is null or ip.valid_upto >= :on)
                        order by (ip.uom is null or ip.uom = i.stock_uom) desc, ip.valid_from desc nulls last
                        limit 1""")
                .param("item", item).param("on", on)
                .query(Double.class).optional();
    }

    public boolean hasActiveEntries(String item, String warehouse) {
        return jdbc.sql("select exists (select 1 from stock_ledger_entry where item_code = :item and warehouse = :wh"
                        + " and not is_cancelled)")
                .param("item", item).param("wh", warehouse).query(Boolean.class).single();
    }

    /**
     * {@code get_or_make_bin} + {@code update_bin_columns}: la giacenza attuale. La quantità
     * prevista ({@code set_projected_qty}) tiene conto di ordinato, impegnato e pianificato.
     */
    public void saveBin(String item, String warehouse, double qty, double valuationRate, double stockValue,
                        String stockUom) {
        jdbc.sql("""
                        insert into bin (item_code, warehouse, actual_qty, projected_qty, valuation_rate, stock_value, stock_uom)
                        values (:item, :wh, :qty, :qty, :rate, :value, :uom)
                        on conflict (item_code, warehouse) do update
                        set actual_qty = excluded.actual_qty,
                            projected_qty = excluded.actual_qty + bin.ordered_qty + bin.indented_qty + bin.planned_qty
                                            - bin.reserved_qty - bin.reserved_qty_for_production,
                            valuation_rate = excluded.valuation_rate, stock_value = excluded.stock_value,
                            stock_uom = excluded.stock_uom""")
                .param("item", item).param("wh", warehouse).param("qty", qty).param("rate", valuationRate)
                .param("value", stockValue).param("uom", stockUom)
                .update();
    }

    /**
     * Movimento di produzione: valore dei componenti usciti (dal registro) più le lavorazioni.
     * Vuoto se il movimento non è di produzione.
     */
    public Optional<Double> manufacturedValue(String voucherNo) {
        return jdbc.sql("""
                        select (se.additional_cost + coalesce((
                                   select sum(abs(sle.stock_value_difference)) from stock_ledger_entry sle
                                   where sle.voucher_type = 'Stock Entry' and sle.voucher_no = se.name
                                     and sle.actual_qty < 0 and not sle.is_cancelled), 0))::float8
                        from stock_entry se where se.name = :n and se.purpose = 'Manufacture'""")
                .param("n", voucherNo).query(Double.class).optional();
    }

    /** {@code check_if_allow_zero_valuation_rate} per le righe dei movimenti. */
    public boolean allowZeroValuationRate(String voucherType, UUID voucherDetailNo) {
        if (!"Stock Entry".equals(voucherType) || voucherDetailNo == null) {
            return false;
        }
        return jdbc.sql("select allow_zero_valuation_rate from stock_entry_detail where name = :d")
                .param("d", voucherDetailNo).query(Boolean.class).optional().orElse(false);
    }

    private static final RowMapper<StockLedgerEntry> MAPPER = (rs, n) -> {
        StockLedgerEntry e = new StockLedgerEntry();
        e.name = rs.getObject("name", UUID.class);
        e.itemCode = rs.getString("item_code");
        e.warehouse = rs.getString("warehouse");
        e.postingDate = rs.getObject("posting_date", LocalDate.class);
        e.postingTime = rs.getObject("posting_time", java.time.LocalTime.class);
        e.voucherType = rs.getString("voucher_type");
        e.voucherNo = rs.getString("voucher_no");
        e.voucherDetailNo = rs.getObject("voucher_detail_no", UUID.class);
        e.actualQty = rs.getDouble("actual_qty");
        e.qtyAfterTransaction = rs.getDouble("qty_after_transaction");
        e.incomingRate = rs.getDouble("incoming_rate");
        e.outgoingRate = rs.getDouble("outgoing_rate");
        e.valuationRate = rs.getDouble("valuation_rate");
        e.stockValue = rs.getDouble("stock_value");
        e.stockValueDifference = rs.getDouble("stock_value_difference");
        e.stockQueue = rs.getString("stock_queue");
        e.stockUom = rs.getString("stock_uom");
        e.recalculateRate = rs.getBoolean("recalculate_rate");
        e.isCancelled = rs.getBoolean("is_cancelled");
        e.creation = rs.getObject("creation", OffsetDateTime.class);
        e.batchNo = rs.getString("batch_no");
        String serials = rs.getString("serial_nos");
        e.serialNos = serials == null || serials.isEmpty() ? null : List.of(serials.split("\n"));
        return e;
    };
}
