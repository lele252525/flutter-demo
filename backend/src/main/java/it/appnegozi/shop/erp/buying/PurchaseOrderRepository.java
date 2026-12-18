package it.appnegozi.shop.erp.buying;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class PurchaseOrderRepository {

    private final JdbcClient jdbc;

    public PurchaseOrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Header(String name, String supplier, String supplierName, LocalDate transactionDate,
                          LocalDate scheduleDate, String setWarehouse, String supplierReference, String status,
                          double totalQty, double netTotal, double totalTaxes, double grandTotal, double perReceived,
                          double perBilled, String remarks, String owner, OffsetDateTime submittedOn,
                          String submittedBy, OffsetDateTime closedOn, String closedBy) {
    }

    public Optional<PurchaseOrder> find(String name) {
        return jdbc.sql("""
                        select o.name, o.supplier, s.supplier_name, o.transaction_date, o.schedule_date, o.set_warehouse,
                               o.supplier_reference, o.status, o.total_qty::float8 as total_qty,
                               o.net_total::float8 as net_total, o.total_taxes::float8 as total_taxes,
                               o.grand_total::float8 as grand_total, o.per_received::float8 as per_received,
                               o.per_billed::float8 as per_billed, o.remarks, o.owner, o.submitted_on, o.submitted_by,
                               o.closed_on, o.closed_by
                        from purchase_order o join supplier s on s.name = o.supplier where o.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new PurchaseOrder(h.name(), h.supplier(), h.supplierName(), h.transactionDate(),
                        h.scheduleDate(), h.setWarehouse(), h.supplierReference(), h.status(), h.totalQty(),
                        h.netTotal(), h.totalTaxes(), h.grandTotal(), h.perReceived(), h.perBilled(), h.remarks(),
                        h.owner(), h.submittedOn(), h.submittedBy(), h.closedOn(), h.closedBy(), items(h.name())));
    }

    public List<PurchaseOrder.Item> items(String parent) {
        return jdbc.sql("""
                        select r.name, r.idx, r.item_code, r.item_name, r.supplier_part_no, r.qty::float8 as qty, r.uom,
                               r.stock_uom, r.conversion_factor::float8 as conversion_factor,
                               r.stock_qty::float8 as stock_qty, r.rate::float8 as rate,
                               r.discount_pct::float8 as discount_pct, r.amount::float8 as amount,
                               r.vat_rate::float8 as vat_rate, r.schedule_date, r.warehouse,
                               r.received_qty::float8 as received_qty, r.billed_amt::float8 as billed_amt, r.remarks
                        from purchase_order_item r where r.parent = :p order by r.idx""")
                .param("p", parent).query(PurchaseOrder.Item.class).list();
    }

    public Optional<PurchaseOrder.Item> item(UUID id) {
        return jdbc.sql("""
                        select r.name, r.idx, r.item_code, r.item_name, r.supplier_part_no, r.qty::float8 as qty, r.uom,
                               r.stock_uom, r.conversion_factor::float8 as conversion_factor,
                               r.stock_qty::float8 as stock_qty, r.rate::float8 as rate,
                               r.discount_pct::float8 as discount_pct, r.amount::float8 as amount,
                               r.vat_rate::float8 as vat_rate, r.schedule_date, r.warehouse,
                               r.received_qty::float8 as received_qty, r.billed_amt::float8 as billed_amt, r.remarks
                        from purchase_order_item r where r.name = :id""")
                .param("id", id).query(PurchaseOrder.Item.class).optional();
    }

    public Optional<String> parentOf(UUID itemId) {
        return jdbc.sql("select parent from purchase_order_item where name = :id").param("id", itemId)
                .query(String.class).optional();
    }

    /**
     * Elenco. {@code status}: uno stato, oppure "late" (in ritardo) o "open" (da ricevere).
     */
    public List<PurchaseOrder.Summary> list(String status, String supplier, String item, LocalDate today, int limit) {
        return jdbc.sql("""
                        select o.name, o.supplier, s.supplier_name, o.transaction_date, o.schedule_date, o.set_warehouse,
                               o.status, o.total_qty::float8 as total_qty, o.net_total::float8 as net_total,
                               o.grand_total::float8 as grand_total, o.per_received::float8 as per_received,
                               o.per_billed::float8 as per_billed,
                               (o.status = 'To Receive' and exists (select 1 from purchase_order_item r where r.parent = o.name
                                    and r.qty > r.received_qty and r.schedule_date < :today)) as late,
                               (select count(*) from purchase_order_item r where r.parent = o.name)::int as items
                        from purchase_order o join supplier s on s.name = o.supplier
                        where (cast(:status as text) is null
                               or (:status = 'open' and o.status = 'To Receive')
                               or (:status = 'late' and o.status = 'To Receive' and exists (
                                    select 1 from purchase_order_item r where r.parent = o.name
                                    and r.qty > r.received_qty and r.schedule_date < :today))
                               or o.status = :status)
                          and (cast(:supplier as text) is null or o.supplier = :supplier)
                          and (cast(:item as text) is null or exists (select 1 from purchase_order_item r
                               where r.parent = o.name and r.item_code = :item))
                        order by o.transaction_date desc, o.name desc
                        limit :limit""")
                .param("status", status).param("supplier", supplier).param("item", item).param("today", today)
                .param("limit", limit).query(PurchaseOrder.Summary.class).list();
    }

    public void insert(PurchaseOrder o) {
        jdbc.sql("""
                        insert into purchase_order (name, supplier, transaction_date, schedule_date, set_warehouse,
                            supplier_reference, status, remarks, owner)
                        values (:name, :supplier, :transactionDate, :scheduleDate, :setWarehouse, :supplierReference,
                            'Draft', :remarks, :owner)""")
                .param("name", o.name()).param("supplier", o.supplier()).param("transactionDate", o.transactionDate())
                .param("scheduleDate", o.scheduleDate()).param("setWarehouse", o.setWarehouse())
                .param("supplierReference", o.supplierReference()).param("remarks", o.remarks())
                .param("owner", o.owner()).update();
    }

    public void updateHeader(PurchaseOrder o) {
        jdbc.sql("""
                        update purchase_order set supplier = :supplier, transaction_date = :transactionDate,
                            schedule_date = :scheduleDate, set_warehouse = :setWarehouse,
                            supplier_reference = :supplierReference, remarks = :remarks, modified = now()
                        where name = :name""")
                .param("name", o.name()).param("supplier", o.supplier()).param("transactionDate", o.transactionDate())
                .param("scheduleDate", o.scheduleDate()).param("setWarehouse", o.setWarehouse())
                .param("supplierReference", o.supplierReference()).param("remarks", o.remarks()).update();
    }

    /** Righe nuove al posto delle vecchie (solo in bozza) e totali. */
    public void replaceItems(String parent, List<PurchaseOrder.Item> rows, double netTotal, double taxes) {
        jdbc.sql("delete from purchase_order_item where parent = :p").param("p", parent).update();
        double totalQty = 0;
        for (PurchaseOrder.Item r : rows) {
            totalQty += r.qty();
            jdbc.sql("""
                            insert into purchase_order_item (parent, idx, item_code, item_name, supplier_part_no, qty, uom,
                                stock_uom, conversion_factor, stock_qty, rate, discount_pct, amount, vat_rate,
                                schedule_date, warehouse, remarks)
                            values (:p, :idx, :item, :itemName, :partNo, :qty, :uom, :stockUom, :cf, :stockQty, :rate,
                                :disc, :amount, :vat, :schedule, :wh, :remarks)""")
                    .param("p", parent).param("idx", r.idx()).param("item", r.itemCode()).param("itemName", r.itemName())
                    .param("partNo", r.supplierPartNo()).param("qty", r.qty()).param("uom", r.uom())
                    .param("stockUom", r.stockUom()).param("cf", r.conversionFactor()).param("stockQty", r.stockQty())
                    .param("rate", r.rate()).param("disc", r.discountPct()).param("amount", r.amount())
                    .param("vat", r.vatRate()).param("schedule", r.scheduleDate()).param("wh", r.warehouse())
                    .param("remarks", r.remarks()).update();
        }
        jdbc.sql("""
                        update purchase_order set total_qty = :q, net_total = :net, total_taxes = :tax,
                            grand_total = :net + :tax, modified = now() where name = :p""")
                .param("q", Money.qty(totalQty)).param("net", netTotal).param("tax", taxes).param("p", parent).update();
    }

    public void setStatus(String name, String status) {
        jdbc.sql("update purchase_order set status = :s, modified = now() where name = :n")
                .param("s", status).param("n", name).update();
    }

    public void submit(String name, String user) {
        jdbc.sql("""
                        update purchase_order set status = 'To Receive', submitted_on = now(), submitted_by = :u,
                            modified = now() where name = :n""")
                .param("u", user).param("n", name).update();
    }

    public void close(String name, String user) {
        jdbc.sql("""
                        update purchase_order set status = 'Closed', closed_on = now(), closed_by = :u, modified = now()
                        where name = :n""")
                .param("u", user).param("n", name).update();
    }

    public void addReceived(UUID itemId, double qtyInLineUom) {
        jdbc.sql("update purchase_order_item set received_qty = greatest(received_qty + :q, 0) where name = :id")
                .param("q", qtyInLineUom).param("id", itemId).update();
    }

    public void addBilled(UUID itemId, double amount) {
        jdbc.sql("update purchase_order_item set billed_amt = billed_amt + :a where name = :id")
                .param("a", amount).param("id", itemId).update();
    }

    /** Percentuali di ricevuto e fatturato (come {@code status_updater}). */
    public void refreshPercentages(String name) {
        jdbc.sql("""
                        update purchase_order o set
                            per_received = coalesce((select round(100 * sum(least(r.received_qty, r.qty) * r.conversion_factor)
                                                          / nullif(sum(r.stock_qty), 0), 2)
                                                     from purchase_order_item r where r.parent = o.name), 0),
                            per_billed = coalesce((select round(100 * least(sum(r.billed_amt), sum(r.amount))
                                                        / nullif(sum(r.amount), 0), 2)
                                                   from purchase_order_item r where r.parent = o.name), 0),
                            modified = now()
                        where o.name = :n""")
                .param("n", name).update();
    }

    public boolean hasReceipts(String name) {
        return jdbc.sql("""
                        select exists (select 1 from purchase_receipt_item ri join purchase_receipt pr on pr.name = ri.parent
                                       where ri.purchase_order = :n and pr.status <> 'Cancelled')""")
                .param("n", name).query(Boolean.class).single();
    }

    public boolean hasInvoices(String name) {
        return jdbc.sql("""
                        select exists (select 1 from purchase_invoice_item ii join purchase_invoice pi on pi.name = ii.parent
                                       where ii.purchase_order = :n and pi.status <> 'Cancelled')""")
                .param("n", name).query(Boolean.class).single();
    }

    public void delete(String name) {
        jdbc.sql("delete from purchase_order where name = :n").param("n", name).update();
    }
}
