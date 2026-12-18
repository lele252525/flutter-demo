/*
 * Ispirato a ERPNext (erpnext/selling/doctype/quotation/quotation.py: validate, on_submit,
 * declare_enquiry_lost, make_sales_order). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: passaggi manuali dell'MVP "SGA" (bozza ↔ inviata, rifiutata, riaperta) e ordine
 * generato con le stesse righe e gli stessi prezzi.
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Offerte ai clienti: bozza, invio, accettazione (diventa un ordine) o rifiuto. */
@Service
public class QuotationService {

    public static final String NAMING_SERIES = "SAL-QTN-.YYYY.-";
    /** Validità proposta di un'offerta, in giorni. */
    public static final int DEFAULT_VALIDITY_DAYS = 30;

    private final JdbcClient jdbc;
    private final CustomerService customers;
    private final SalesLines lines;
    private final NamingSeries naming;
    private final Clock clock;

    public QuotationService(JdbcClient jdbc, CustomerService customers, SalesLines lines, NamingSeries naming,
                            Clock clock) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.lines = lines;
        this.naming = naming;
        this.clock = clock;
    }

    private record Header(String name, String customer, String customerName, LocalDate transactionDate,
                          LocalDate validTill, String status, String lostReason, double totalQty, double netTotal,
                          double totalTaxes, double grandTotal, String remarks, String owner, String salesOrder) {
    }

    public Optional<Quotation> find(String name) {
        return jdbc.sql("""
                        select q.name, q.customer, c.customer_name, q.transaction_date, q.valid_till, q.status, q.lost_reason,
                               q.total_qty::float8 as total_qty, q.net_total::float8 as net_total,
                               q.total_taxes::float8 as total_taxes, q.grand_total::float8 as grand_total, q.remarks, q.owner,
                               (select o.name from sales_order o where o.quotation = q.name and o.status <> 'Cancelled'
                                order by o.creation desc limit 1) as sales_order
                        from quotation q join customer c on c.name = q.customer where q.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new Quotation(h.name(), h.customer(), h.customerName(), h.transactionDate(), h.validTill(),
                        h.status(), h.lostReason(), h.totalQty(), h.netTotal(), h.totalTaxes(), h.grandTotal(),
                        h.remarks(), h.owner(), h.salesOrder(), items(h.name())));
    }

    public Quotation get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Offerta", name));
    }

    List<Quotation.Item> items(String parent) {
        return jdbc.sql("""
                        select name, idx, item_code, item_name, qty::float8 as qty, uom, stock_uom,
                               conversion_factor::float8 as conversion_factor, stock_qty::float8 as stock_qty,
                               rate::float8 as rate, discount_pct::float8 as discount_pct, amount::float8 as amount,
                               vat_rate::float8 as vat_rate, vat_nature, remarks
                        from quotation_item where parent = :p order by idx""")
                .param("p", parent).query(Quotation.Item.class).list();
    }

    /** {@code status}: uno stato oppure "expired" (inviate e scadute). */
    public List<Quotation.Summary> list(String status, String customer, int limit) {
        return jdbc.sql("""
                        select q.name, q.customer, c.customer_name, q.transaction_date, q.valid_till, q.status,
                               (q.status = 'Open' and q.valid_till < :today) as expired,
                               q.net_total::float8 as net_total, q.grand_total::float8 as grand_total,
                               (select o.name from sales_order o where o.quotation = q.name and o.status <> 'Cancelled'
                                order by o.creation desc limit 1) as sales_order
                        from quotation q join customer c on c.name = q.customer
                        where (cast(:status as text) is null or q.status = :status
                               or (:status = 'expired' and q.status = 'Open' and q.valid_till < :today))
                          and (cast(:customer as text) is null or q.customer = :customer)
                        order by q.transaction_date desc, q.name desc limit :limit""")
                .param("status", blankToNull(status)).param("customer", blankToNull(customer))
                .param("today", LocalDate.now(clock)).param("limit", Math.min(Math.max(limit, 1), 500))
                .query(Quotation.Summary.class).list();
    }

    @Transactional
    public Quotation create(Quotation.Form form, String owner) {
        LocalDate date = form.transactionDate() == null ? LocalDate.now(clock) : form.transactionDate();
        String name = naming.next(NAMING_SERIES, date);
        save(name, form, date, owner, true);
        return get(name);
    }

    @Transactional
    public Quotation update(String name, Quotation.Form form) {
        Quotation q = get(name);
        if (!q.draft()) {
            throw new ValidationError("Si modifica solo un'offerta in bozza: riportala in bozza");
        }
        LocalDate date = form.transactionDate() == null ? q.transactionDate() : form.transactionDate();
        if (date.getYear() != q.transactionDate().getYear()) {
            throw new ValidationError("La data deve restare nell'anno " + q.transactionDate().getYear()
                    + " della numerazione");
        }
        save(name, form, date, q.owner(), false);
        return get(name);
    }

    private void save(String name, Quotation.Form form, LocalDate date, String owner, boolean isNew) {
        Customer customer = customers.requireActive(form.customer());
        LocalDate validTill = form.validTill() == null ? date.plusDays(DEFAULT_VALIDITY_DAYS) : form.validTill();
        if (validTill.isBefore(date)) {
            throw new ValidationError("La validità non può finire prima della data dell'offerta");
        }
        List<SalesLines.Line> rows = lines.validate(form.items(), customer, null, date, null);
        double net = Money.eur(rows.stream().mapToDouble(SalesLines.Line::amount).sum());
        double taxes = Vat.taxes(SalesLines.amounts(rows));
        double qty = Money.qty(rows.stream().mapToDouble(SalesLines.Line::qty).sum());
        if (isNew) {
            jdbc.sql("""
                            insert into quotation (name, customer, transaction_date, valid_till, remarks, owner)
                            values (:n, :c, :d, :v, :r, :o)""")
                    .param("n", name).param("c", customer.name()).param("d", date).param("v", validTill)
                    .param("r", blankToNull(form.remarks())).param("o", owner).update();
        }
        jdbc.sql("""
                        update quotation set customer = :c, transaction_date = :d, valid_till = :v, remarks = :r,
                            total_qty = :q, net_total = :net, total_taxes = :tax, grand_total = :net + :tax, modified = now()
                        where name = :n""")
                .param("n", name).param("c", customer.name()).param("d", date).param("v", validTill)
                .param("r", blankToNull(form.remarks())).param("q", qty).param("net", net).param("tax", taxes).update();
        jdbc.sql("delete from quotation_item where parent = :p").param("p", name).update();
        for (SalesLines.Line r : rows) {
            jdbc.sql("""
                            insert into quotation_item (parent, idx, item_code, item_name, qty, uom, stock_uom,
                                conversion_factor, stock_qty, rate, discount_pct, amount, vat_rate, vat_nature, remarks)
                            values (:p, :idx, :item, :itemName, :qty, :uom, :stockUom, :cf, :stockQty, :rate, :disc,
                                :amount, :vat, :nature, :remarks)""")
                    .param("p", name).param("idx", r.idx()).param("item", r.itemCode()).param("itemName", r.itemName())
                    .param("qty", r.qty()).param("uom", r.uom()).param("stockUom", r.stockUom()).param("cf", r.cf())
                    .param("stockQty", r.stockQty()).param("rate", r.rate()).param("disc", r.discountPct())
                    .param("amount", r.amount()).param("vat", r.vatRate()).param("nature", r.vatNature())
                    .param("remarks", r.remarks()).update();
        }
    }

    @Transactional
    public void delete(String name) {
        Quotation q = get(name);
        if (Quotation.ORDERED.equals(q.status()) || q.salesOrder() != null) {
            throw new ValidationError("L'offerta è diventata l'ordine " + q.salesOrder() + ": non si elimina");
        }
        jdbc.sql("delete from quotation where name = :n").param("n", name).update();
    }

    /**
     * Passaggi manuali: bozza ↔ inviata, bozza o inviata → rifiutata (con il motivo),
     * rifiutata → bozza. "Accettata" si raggiunge solo creando l'ordine.
     */
    @Transactional
    public Quotation setStatus(String name, String status, String reason) {
        Quotation q = get(name);
        String from = q.status();
        boolean ok = switch (status == null ? "" : status) {
            case Quotation.OPEN -> Quotation.DRAFT.equals(from);
            case Quotation.DRAFT -> Quotation.OPEN.equals(from) || Quotation.LOST.equals(from);
            case Quotation.LOST -> Quotation.DRAFT.equals(from) || Quotation.OPEN.equals(from);
            default -> false;
        };
        if (!ok) {
            throw new ValidationError("L'offerta " + name + " non può passare da \"" + label(from) + "\" a \""
                    + label(status) + "\"");
        }
        jdbc.sql("update quotation set status = :s, lost_reason = :r, modified = now() where name = :n")
                .param("s", status).param("r", Quotation.LOST.equals(status) ? blankToNull(reason) : null)
                .param("n", name).update();
        return get(name);
    }

    /** Dopo l'ordine: accettata. Se l'ordine si elimina, torna inviata. */
    void markOrdered(String name, boolean ordered) {
        jdbc.sql("update quotation set status = :s, modified = now() where name = :n")
                .param("s", ordered ? Quotation.ORDERED : Quotation.OPEN).param("n", name).update();
    }

    public static String label(String status) {
        return switch (status == null ? "" : status) {
            case Quotation.DRAFT -> "bozza";
            case Quotation.OPEN -> "inviata";
            case Quotation.ORDERED -> "accettata";
            case Quotation.LOST -> "rifiutata";
            default -> String.valueOf(status);
        };
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
