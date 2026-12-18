package it.appnegozi.shop.erp.buying;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class PurchaseInvoiceRepository {

    private final JdbcClient jdbc;

    public PurchaseInvoiceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Header(String name, String supplier, String supplierName, String billNo, LocalDate billDate,
                          LocalDate postingDate, LocalDate dueDate, String status, double netTotal, double totalTaxes,
                          double grandTotal, double outstandingAmount, String remarks, String owner,
                          OffsetDateTime submittedOn, String submittedBy) {
    }

    public Optional<PurchaseInvoice> find(String name, LocalDate today) {
        return jdbc.sql("""
                        select p.name, p.supplier, s.supplier_name, p.bill_no, p.bill_date, p.posting_date, p.due_date,
                               p.status, p.net_total::float8 as net_total, p.total_taxes::float8 as total_taxes,
                               p.grand_total::float8 as grand_total, p.outstanding_amount::float8 as outstanding_amount,
                               p.remarks, p.owner, p.submitted_on, p.submitted_by
                        from purchase_invoice p join supplier s on s.name = p.supplier where p.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> {
                    List<PurchaseInvoice.Item> items = items(h.name());
                    return new PurchaseInvoice(h.name(), h.supplier(), h.supplierName(), h.billNo(), h.billDate(),
                            h.postingDate(), h.dueDate(), h.status(),
                            PurchaseInvoice.paymentStatus(h.status(), h.grandTotal(), h.outstandingAmount(), h.dueDate(), today),
                            h.netTotal(), h.totalTaxes(), h.grandTotal(), h.outstandingAmount(), h.remarks(), h.owner(),
                            h.submittedOn(), h.submittedBy(), items, vatLines(items), payments(h.name()));
                });
    }

    public List<PurchaseInvoice.Item> items(String parent) {
        return jdbc.sql("""
                        select r.name, r.idx, r.item_code, r.description, r.qty::float8 as qty, r.uom,
                               r.rate::float8 as rate, r.amount::float8 as amount, r.vat_rate::float8 as vat_rate,
                               r.vat_nature, r.purchase_order, r.purchase_order_item, r.purchase_receipt,
                               r.purchase_receipt_item,
                               coalesce(ri.rate, case when oi.name is not null
                                   then oi.rate * (1 - oi.discount_pct / 100) end)::float8 as expected_rate
                        from purchase_invoice_item r
                        left join purchase_receipt_item ri on ri.name = r.purchase_receipt_item
                        left join purchase_order_item oi on oi.name = r.purchase_order_item
                        where r.parent = :p order by r.idx""")
                .param("p", parent).query(PurchaseInvoice.Item.class).list();
    }

    /** Castelletto IVA: imponibile per aliquota (o natura) e imposta calcolata sul totale di ognuna. */
    public static List<PurchaseInvoice.VatLine> vatLines(List<PurchaseInvoice.Item> items) {
        Map<String, double[]> groups = new LinkedHashMap<>();
        Map<String, Object[]> keys = new LinkedHashMap<>();
        for (PurchaseInvoice.Item i : items) {
            String key = i.vatRate() + "|" + (i.vatNature() == null ? "" : i.vatNature());
            groups.computeIfAbsent(key, k -> new double[1])[0] += i.amount();
            keys.putIfAbsent(key, new Object[]{i.vatRate(), i.vatNature()});
        }
        List<PurchaseInvoice.VatLine> out = new ArrayList<>();
        for (var e : groups.entrySet()) {
            double rate = (Double) keys.get(e.getKey())[0];
            double taxable = Money.eur(e.getValue()[0]);
            out.add(new PurchaseInvoice.VatLine(rate, (String) keys.get(e.getKey())[1], taxable, Money.vat(taxable, rate)));
        }
        out.sort((a, b) -> Double.compare(b.vatRate(), a.vatRate()));
        return out;
    }

    public List<PurchaseInvoice.Payment> payments(String invoice) {
        return jdbc.sql("""
                        select name, payment_date, amount::float8 as amount, mode_of_payment, reference, remarks, owner
                        from supplier_payment where purchase_invoice = :n order by payment_date, creation""")
                .param("n", invoice).query(PurchaseInvoice.Payment.class).list();
    }

    /**
     * Elenco. {@code state}: uno stato del documento, oppure "unpaid" (con residuo), "overdue"
     * (scadute), "paid" (pagate).
     */
    public List<PurchaseInvoice.Summary> list(String state, String supplier, LocalDate from, LocalDate to,
                                              LocalDate today, int limit) {
        return jdbc.sql("""
                        select p.name, p.supplier, s.supplier_name, p.bill_no, p.bill_date, p.due_date, p.status,
                               p.net_total::float8 as net_total, p.total_taxes::float8 as total_taxes,
                               p.grand_total::float8 as grand_total, p.outstanding_amount::float8 as outstanding_amount
                        from purchase_invoice p join supplier s on s.name = p.supplier
                        where (cast(:state as text) is null
                               or (:state = 'unpaid' and p.status = 'Submitted' and p.outstanding_amount > 0.005)
                               or (:state = 'overdue' and p.status = 'Submitted' and p.outstanding_amount > 0.005
                                   and p.due_date < :today)
                               or (:state = 'paid' and p.status = 'Submitted' and p.outstanding_amount <= 0.005)
                               or p.status = :state)
                          and (cast(:supplier as text) is null or p.supplier = :supplier)
                          and (cast(:from as date) is null or p.bill_date >= :from)
                          and (cast(:to as date) is null or p.bill_date <= :to)
                        order by p.bill_date desc, p.name desc
                        limit :limit""")
                .param("state", state).param("supplier", supplier).param("from", from).param("to", to)
                .param("today", today).param("limit", limit)
                .query((rs, n) -> new PurchaseInvoice.Summary(rs.getString("name"), rs.getString("supplier"),
                        rs.getString("supplier_name"), rs.getString("bill_no"),
                        rs.getObject("bill_date", LocalDate.class), rs.getObject("due_date", LocalDate.class),
                        rs.getString("status"),
                        PurchaseInvoice.paymentStatus(rs.getString("status"), rs.getDouble("grand_total"),
                                rs.getDouble("outstanding_amount"), rs.getObject("due_date", LocalDate.class), today),
                        rs.getDouble("net_total"), rs.getDouble("total_taxes"), rs.getDouble("grand_total"),
                        rs.getDouble("outstanding_amount")))
                .list();
    }

    /** Un'altra fattura (non annullata) dello stesso fornitore con lo stesso numero nello stesso anno. */
    public Optional<String> duplicate(String supplier, String billNo, int year, String self) {
        return jdbc.sql("""
                        select name from purchase_invoice
                        where supplier = :s and upper(bill_no) = upper(:b) and extract(year from bill_date) = :y
                          and status <> 'Cancelled' and name <> :self limit 1""")
                .param("s", supplier).param("b", billNo).param("y", year).param("self", self == null ? "" : self)
                .query(String.class).optional();
    }

    public void insert(String name, PurchaseInvoice.Form f, String supplier, LocalDate posting, LocalDate due,
                       String owner) {
        jdbc.sql("""
                        insert into purchase_invoice (name, supplier, bill_no, bill_date, posting_date, due_date, status,
                            remarks, owner)
                        values (:n, :s, :b, :bd, :pd, :dd, 'Draft', :r, :o)""")
                .param("n", name).param("s", supplier).param("b", f.billNo().strip()).param("bd", f.billDate())
                .param("pd", posting).param("dd", due).param("r", blank(f.remarks()) ? null : f.remarks().strip())
                .param("o", owner).update();
    }

    public void updateHeader(String name, PurchaseInvoice.Form f, String supplier, LocalDate posting, LocalDate due) {
        jdbc.sql("""
                        update purchase_invoice set supplier = :s, bill_no = :b, bill_date = :bd, posting_date = :pd,
                            due_date = :dd, remarks = :r, modified = now() where name = :n""")
                .param("n", name).param("s", supplier).param("b", f.billNo().strip()).param("bd", f.billDate())
                .param("pd", posting).param("dd", due).param("r", blank(f.remarks()) ? null : f.remarks().strip())
                .update();
    }

    public void replaceItems(String parent, List<PurchaseInvoice.Item> rows) {
        jdbc.sql("delete from purchase_invoice_item where parent = :p").param("p", parent).update();
        for (PurchaseInvoice.Item r : rows) {
            jdbc.sql("""
                            insert into purchase_invoice_item (parent, idx, item_code, description, qty, uom, rate, amount,
                                vat_rate, vat_nature, purchase_order, purchase_order_item, purchase_receipt,
                                purchase_receipt_item)
                            values (:p, :idx, :item, :d, :q, :u, :rate, :a, :vr, :vn, :po, :poi, :pr, :pri)""")
                    .param("p", parent).param("idx", r.idx()).param("item", r.itemCode()).param("d", r.description())
                    .param("q", r.qty()).param("u", r.uom()).param("rate", r.rate()).param("a", r.amount())
                    .param("vr", r.vatRate()).param("vn", r.vatNature()).param("po", r.purchaseOrder())
                    .param("poi", r.purchaseOrderItem()).param("pr", r.purchaseReceipt())
                    .param("pri", r.purchaseReceiptItem()).update();
        }
        List<PurchaseInvoice.VatLine> vat = vatLines(items(parent));
        double net = Money.eur(vat.stream().mapToDouble(PurchaseInvoice.VatLine::taxable).sum());
        double tax = Money.eur(vat.stream().mapToDouble(PurchaseInvoice.VatLine::tax).sum());
        jdbc.sql("""
                        update purchase_invoice set net_total = :net, total_taxes = :tax, grand_total = :net + :tax,
                            modified = now() where name = :p""")
                .param("net", net).param("tax", tax).param("p", parent).update();
    }

    public void submit(String name, String user) {
        jdbc.sql("""
                        update purchase_invoice set status = 'Submitted', outstanding_amount = grand_total,
                            submitted_on = now(), submitted_by = :u, modified = now() where name = :n""")
                .param("u", user).param("n", name).update();
    }

    public void cancel(String name) {
        jdbc.sql("update purchase_invoice set status = 'Cancelled', outstanding_amount = 0, modified = now() where name = :n")
                .param("n", name).update();
    }

    public void insertPayment(String name, String invoice, String supplier, PurchaseInvoice.PaymentForm f,
                              LocalDate date, double amount, String mode, String owner) {
        jdbc.sql("""
                        insert into supplier_payment (name, purchase_invoice, supplier, payment_date, amount,
                            mode_of_payment, reference, remarks, owner)
                        values (:n, :i, :s, :d, :a, :m, :ref, :r, :o)""")
                .param("n", name).param("i", invoice).param("s", supplier).param("d", date).param("a", amount)
                .param("m", mode).param("ref", blank(f.reference()) ? null : f.reference().strip())
                .param("r", blank(f.remarks()) ? null : f.remarks().strip()).param("o", owner).update();
    }

    public Optional<String> invoiceOfPayment(String payment) {
        return jdbc.sql("select purchase_invoice from supplier_payment where name = :n").param("n", payment)
                .query(String.class).optional();
    }

    public void deletePayment(String payment) {
        jdbc.sql("delete from supplier_payment where name = :n").param("n", payment).update();
    }

    /** Residuo = totale meno i pagamenti. */
    public void refreshOutstanding(String invoice) {
        jdbc.sql("""
                        update purchase_invoice p set outstanding_amount = greatest(p.grand_total - coalesce(
                            (select sum(amount) from supplier_payment where purchase_invoice = p.name), 0), 0),
                            modified = now()
                        where p.name = :n""")
                .param("n", invoice).update();
    }

    public void delete(String name) {
        jdbc.sql("delete from purchase_invoice where name = :n").param("n", name).update();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
