package it.appnegozi.shop.erp.buying;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class PurchaseReceiptRepository {

    private static final String ITEM_COLUMNS = """
            r.name, r.idx, r.item_code, r.item_name, r.qty::float8 as qty, r.uom, r.stock_uom,
            r.conversion_factor::float8 as conversion_factor, r.stock_qty::float8 as stock_qty, r.rate::float8 as rate,
            r.amount::float8 as amount, r.vat_rate::float8 as vat_rate, r.warehouse, r.purchase_order,
            r.purchase_order_item, r.return_of, r.returned_qty::float8 as returned_qty,
            r.billed_amt::float8 as billed_amt, r.batch_no, r.expiry_date, r.serial_no, r.remarks""";

    private final JdbcClient jdbc;

    public PurchaseReceiptRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Header(String name, String supplier, String supplierName, LocalDate postingDate,
                          String setWarehouse, String supplierDeliveryNote, boolean isReturn, String returnAgainst,
                          String status, double totalQty, double netTotal, double perBilled, String stockEntry,
                          String remarks, String owner, OffsetDateTime submittedOn, String submittedBy) {
    }

    public Optional<PurchaseReceipt> find(String name) {
        return jdbc.sql("""
                        select p.name, p.supplier, s.supplier_name, p.posting_date, p.set_warehouse,
                               p.supplier_delivery_note, p.is_return, p.return_against, p.status,
                               p.total_qty::float8 as total_qty, p.net_total::float8 as net_total,
                               p.per_billed::float8 as per_billed, p.stock_entry, p.remarks, p.owner, p.submitted_on,
                               p.submitted_by
                        from purchase_receipt p join supplier s on s.name = p.supplier where p.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new PurchaseReceipt(h.name(), h.supplier(), h.supplierName(), h.postingDate(),
                        h.setWarehouse(), h.supplierDeliveryNote(), h.isReturn(), h.returnAgainst(), h.status(),
                        h.totalQty(), h.netTotal(), h.perBilled(), h.stockEntry(), h.remarks(), h.owner(),
                        h.submittedOn(), h.submittedBy(), items(h.name())));
    }

    public List<PurchaseReceipt.Item> items(String parent) {
        return jdbc.sql("select " + ITEM_COLUMNS + " from purchase_receipt_item r where r.parent = :p order by r.idx")
                .param("p", parent).query(PurchaseReceipt.Item.class).list();
    }

    public Optional<PurchaseReceipt.Item> item(UUID id) {
        return jdbc.sql("select " + ITEM_COLUMNS + " from purchase_receipt_item r where r.name = :id")
                .param("id", id).query(PurchaseReceipt.Item.class).optional();
    }

    public Optional<String> parentOf(UUID itemId) {
        return jdbc.sql("select parent from purchase_receipt_item where name = :id").param("id", itemId)
                .query(String.class).optional();
    }

    public List<PurchaseReceipt.Summary> list(String status, String supplier, String order, Boolean returns, int limit) {
        return jdbc.sql("""
                        select p.name, p.supplier, s.supplier_name, p.posting_date, p.supplier_delivery_note, p.is_return,
                               p.return_against, p.status, p.total_qty::float8 as total_qty,
                               p.net_total::float8 as net_total, p.per_billed::float8 as per_billed,
                               (select string_agg(distinct r.purchase_order, ', ') from purchase_receipt_item r
                                where r.parent = p.name) as orders
                        from purchase_receipt p join supplier s on s.name = p.supplier
                        where (cast(:status as text) is null or p.status = :status)
                          and (cast(:supplier as text) is null or p.supplier = :supplier)
                          and (cast(:returns as boolean) is null or p.is_return = :returns)
                          and (cast(:order as text) is null or exists (select 1 from purchase_receipt_item r
                               where r.parent = p.name and r.purchase_order = :order))
                        order by p.posting_date desc, p.name desc
                        limit :limit""")
                .param("status", status).param("supplier", supplier).param("order", order).param("returns", returns)
                .param("limit", limit).query(PurchaseReceipt.Summary.class).list();
    }

    public void insert(PurchaseReceipt p) {
        jdbc.sql("""
                        insert into purchase_receipt (name, supplier, posting_date, set_warehouse, supplier_delivery_note,
                            is_return, return_against, status, remarks, owner)
                        values (:name, :supplier, :date, :wh, :ddt, :ret, :against, 'Draft', :remarks, :owner)""")
                .param("name", p.name()).param("supplier", p.supplier()).param("date", p.postingDate())
                .param("wh", p.setWarehouse()).param("ddt", p.supplierDeliveryNote()).param("ret", p.isReturn())
                .param("against", p.returnAgainst()).param("remarks", p.remarks()).param("owner", p.owner()).update();
    }

    public void updateHeader(PurchaseReceipt p) {
        jdbc.sql("""
                        update purchase_receipt set supplier = :supplier, posting_date = :date, set_warehouse = :wh,
                            supplier_delivery_note = :ddt, remarks = :remarks, modified = now()
                        where name = :name""")
                .param("name", p.name()).param("supplier", p.supplier()).param("date", p.postingDate())
                .param("wh", p.setWarehouse()).param("ddt", p.supplierDeliveryNote()).param("remarks", p.remarks())
                .update();
    }

    public void replaceItems(String parent, List<PurchaseReceipt.Item> rows) {
        jdbc.sql("delete from purchase_receipt_item where parent = :p").param("p", parent).update();
        double qty = 0;
        double net = 0;
        for (PurchaseReceipt.Item r : rows) {
            qty += r.qty();
            net += r.amount();
            jdbc.sql("""
                            insert into purchase_receipt_item (parent, idx, item_code, item_name, qty, uom, stock_uom,
                                conversion_factor, stock_qty, rate, amount, vat_rate, warehouse, purchase_order,
                                purchase_order_item, return_of, batch_no, expiry_date, serial_no, remarks)
                            values (:p, :idx, :item, :itemName, :qty, :uom, :stockUom, :cf, :stockQty, :rate, :amount,
                                :vat, :wh, :po, :poi, :ret, :batch, :expiry, :serial, :remarks)""")
                    .param("p", parent).param("idx", r.idx()).param("item", r.itemCode())
                    .param("itemName", r.itemName()).param("qty", r.qty()).param("uom", r.uom())
                    .param("stockUom", r.stockUom()).param("cf", r.conversionFactor()).param("stockQty", r.stockQty())
                    .param("rate", r.rate()).param("amount", r.amount()).param("vat", r.vatRate())
                    .param("wh", r.warehouse()).param("po", r.purchaseOrder()).param("poi", r.purchaseOrderItem())
                    .param("ret", r.returnOf()).param("batch", r.batchNo()).param("expiry", r.expiryDate())
                    .param("serial", r.serialNo()).param("remarks", r.remarks()).update();
        }
        jdbc.sql("update purchase_receipt set total_qty = :q, net_total = :n, modified = now() where name = :p")
                .param("q", Money.qty(qty)).param("n", Money.eur(net)).param("p", parent).update();
    }

    public void setTracking(UUID itemId, String batch, LocalDate expiry, String serials) {
        jdbc.sql("update purchase_receipt_item set batch_no = :b, expiry_date = :e, serial_no = :s where name = :id")
                .param("b", batch).param("e", expiry).param("s", serials).param("id", itemId).update();
    }

    public void submit(String name, String stockEntry, String user) {
        jdbc.sql("""
                        update purchase_receipt set status = 'Completed', stock_entry = :se, submitted_on = now(),
                            submitted_by = :u, modified = now() where name = :n""")
                .param("se", stockEntry).param("u", user).param("n", name).update();
    }

    public void setStatus(String name, String status) {
        jdbc.sql("update purchase_receipt set status = :s, modified = now() where name = :n")
                .param("s", status).param("n", name).update();
    }

    public void addReturned(UUID itemId, double qty) {
        jdbc.sql("update purchase_receipt_item set returned_qty = greatest(returned_qty + :q, 0) where name = :id")
                .param("q", qty).param("id", itemId).update();
    }

    public void addBilled(UUID itemId, double amount) {
        jdbc.sql("update purchase_receipt_item set billed_amt = billed_amt + :a where name = :id")
                .param("a", amount).param("id", itemId).update();
    }

    public void refreshPerBilled(String name) {
        jdbc.sql("""
                        update purchase_receipt p set per_billed = coalesce((
                            select round(100 * least(sum(r.billed_amt), sum(r.amount - r.returned_qty * r.rate))
                                   / nullif(sum(r.amount - r.returned_qty * r.rate), 0), 2)
                            from purchase_receipt_item r where r.parent = p.name), 0), modified = now()
                        where p.name = :n""")
                .param("n", name).update();
    }

    public boolean hasActiveInvoices(String name) {
        return jdbc.sql("""
                        select exists (select 1 from purchase_invoice_item ii join purchase_invoice pi on pi.name = ii.parent
                                       where ii.purchase_receipt = :n and pi.status <> 'Cancelled')""")
                .param("n", name).query(Boolean.class).single();
    }

    public List<String> activeReturns(String name) {
        return jdbc.sql("select name from purchase_receipt where return_against = :n and status <> 'Cancelled' order by name")
                .param("n", name).query(String.class).list();
    }

    public void delete(String name) {
        jdbc.sql("delete from purchase_receipt where name = :n").param("n", name).update();
    }
}
