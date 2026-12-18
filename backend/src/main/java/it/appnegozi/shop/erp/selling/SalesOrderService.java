/*
 * Ispirato a ERPNext (erpnext/selling/doctype/sales_order/sales_order.py: validate, on_submit,
 * on_cancel, update_status, check_credit_limit; erpnext/controllers/status_updater.py:
 * per_delivered, per_billed). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: evasione ricalcolata dai DDT e dalle fatture emessi (anche dai resi e dalle note
 * di credito), chiusura a saldo e riattivazione come nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ordini dei clienti: bozza, conferma (impegna la merce), evasione, chiusura a saldo, annullamento. */
@Service
public class SalesOrderService {

    public static final String NAMING_SERIES = "SAL-ORD-.YYYY.-";

    private final JdbcClient jdbc;
    private final CustomerService customers;
    private final QuotationService quotations;
    private final SalesLines lines;
    private final ReservedQty reserved;
    private final WarehouseService warehouses;
    private final StockSettingsRepository stockSettings;
    private final NamingSeries naming;
    private final Clock clock;

    public SalesOrderService(JdbcClient jdbc, CustomerService customers, QuotationService quotations, SalesLines lines,
                             ReservedQty reserved, WarehouseService warehouses, StockSettingsRepository stockSettings,
                             NamingSeries naming, Clock clock) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.quotations = quotations;
        this.lines = lines;
        this.reserved = reserved;
        this.warehouses = warehouses;
        this.stockSettings = stockSettings;
        this.naming = naming;
        this.clock = clock;
    }

    private record Header(String name, String customer, String customerName, LocalDate transactionDate,
                          LocalDate deliveryDate, String setWarehouse, String customerPo, String quotation,
                          String status, double totalQty, double netTotal, double totalTaxes, double grandTotal,
                          double perDelivered, double perBilled, String remarks, String owner) {
    }

    public Optional<SalesOrder> find(String name) {
        return jdbc.sql("""
                        select o.name, o.customer, c.customer_name, o.transaction_date, o.delivery_date, o.set_warehouse,
                               o.customer_po, o.quotation, o.status, o.total_qty::float8 as total_qty,
                               o.net_total::float8 as net_total, o.total_taxes::float8 as total_taxes,
                               o.grand_total::float8 as grand_total, o.per_delivered::float8 as per_delivered,
                               o.per_billed::float8 as per_billed, o.remarks, o.owner
                        from sales_order o join customer c on c.name = o.customer where o.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new SalesOrder(h.name(), h.customer(), h.customerName(), h.transactionDate(),
                        h.deliveryDate(), h.setWarehouse(), h.customerPo(), h.quotation(), h.status(), h.totalQty(),
                        h.netTotal(), h.totalTaxes(), h.grandTotal(), h.perDelivered(), h.perBilled(), h.remarks(),
                        h.owner(), items(h.name())));
    }

    public SalesOrder get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Ordine cliente", name));
    }

    List<SalesOrder.Item> items(String parent) {
        return jdbc.sql("""
                        select r.name, r.idx, r.item_code, r.item_name, r.qty::float8 as qty, r.uom, r.stock_uom,
                               r.conversion_factor::float8 as conversion_factor, r.stock_qty::float8 as stock_qty,
                               r.rate::float8 as rate, r.discount_pct::float8 as discount_pct, r.amount::float8 as amount,
                               r.vat_rate::float8 as vat_rate, r.vat_nature, r.delivery_date, r.warehouse,
                               r.delivered_qty::float8 as delivered_qty, r.billed_qty::float8 as billed_qty,
                               coalesce((select b.actual_qty from bin b where b.item_code = r.item_code
                                         and b.warehouse = r.warehouse), 0)::float8 as actual_qty, r.remarks
                        from sales_order_item r where r.parent = :p order by r.idx""")
                .param("p", parent).query(SalesOrder.Item.class).list();
    }

    /**
     * {@code status}: uno stato, oppure "to_deliver" (da consegnare), "to_bill" (da fatturare),
     * "late" (da consegnare e in ritardo), "open" (confermati non evasi).
     */
    public List<SalesOrder.Summary> list(String status, String customer, String item, int limit) {
        return jdbc.sql("""
                        select o.name, o.customer, c.customer_name, o.transaction_date, o.delivery_date, o.status,
                               o.grand_total::float8 as grand_total, o.per_delivered::float8 as per_delivered,
                               o.per_billed::float8 as per_billed,
                               (o.status in ('To Deliver and Bill', 'To Deliver') and o.delivery_date < :today) as late
                        from sales_order o join customer c on c.name = o.customer
                        where (cast(:status as text) is null
                               or o.status = :status
                               or (:status = 'to_deliver' and o.status in ('To Deliver and Bill', 'To Deliver'))
                               or (:status = 'to_bill' and o.status in ('To Deliver and Bill', 'To Bill'))
                               or (:status = 'open' and o.status in ('To Deliver and Bill', 'To Deliver', 'To Bill'))
                               or (:status = 'late' and o.status in ('To Deliver and Bill', 'To Deliver')
                                   and o.delivery_date < :today))
                          and (cast(:customer as text) is null or o.customer = :customer)
                          and (cast(:item as text) is null
                               or exists (select 1 from sales_order_item r where r.parent = o.name and r.item_code = :item))
                        order by case when o.status = 'Draft' then 0 else 1 end, o.delivery_date, o.name desc
                        limit :limit""")
                .param("status", QuotationService.blankToNull(status)).param("customer", QuotationService.blankToNull(customer))
                .param("item", QuotationService.blankToNull(item)).param("today", LocalDate.now(clock))
                .param("limit", Math.min(Math.max(limit, 1), 500))
                .query(SalesOrder.Summary.class).list();
    }

    @Transactional
    public SalesOrder create(SalesOrder.Form form, String owner) {
        LocalDate date = form.transactionDate() == null ? LocalDate.now(clock) : form.transactionDate();
        String name = naming.next(NAMING_SERIES, date);
        save(name, form, date, owner, null, true);
        return get(name);
    }

    @Transactional
    public SalesOrder update(String name, SalesOrder.Form form) {
        SalesOrder o = get(name);
        requireDraft(o);
        LocalDate date = form.transactionDate() == null ? o.transactionDate() : form.transactionDate();
        if (date.getYear() != o.transactionDate().getYear()) {
            throw new ValidationError("La data deve restare nell'anno " + o.transactionDate().getYear()
                    + " della numerazione");
        }
        save(name, form, date, o.owner(), o.quotation(), false);
        return get(name);
    }

    /** {@code make_sales_order}: l'offerta diventa un ordine in bozza con le stesse righe e gli stessi prezzi. */
    @Transactional
    public SalesOrder fromQuotation(String quotationName, LocalDate deliveryDate, String owner) {
        Quotation q = quotations.get(quotationName);
        if (q.salesOrder() != null) {
            throw new ValidationError("L'offerta è già diventata l'ordine " + q.salesOrder());
        }
        if (!Quotation.OPEN.equals(q.status()) && !Quotation.DRAFT.equals(q.status())) {
            throw new ValidationError("L'offerta " + quotationName + " è " + QuotationService.label(q.status())
                    + ": non diventa un ordine");
        }
        LocalDate today = LocalDate.now(clock);
        if (q.validTill().isBefore(today)) {
            throw new ValidationError("L'offerta è scaduta il " + q.validTill() + ": aggiorna la validità prima di accettarla");
        }
        List<SalesLines.Row> rows = q.items().stream()
                .map(i -> new SalesLines.Row(i.itemCode(), null, i.qty(), i.uom(), i.rate(), i.discountPct(),
                        i.vatRate(), i.vatNature(), null, null, i.remarks()))
                .toList();
        String name = naming.next(NAMING_SERIES, today);
        save(name, new SalesOrder.Form(q.customer(), today, deliveryDate, null, null, q.remarks(), rows), today, owner,
                quotationName, true);
        quotations.markOrdered(quotationName, true);
        return get(name);
    }

    private void save(String name, SalesOrder.Form form, LocalDate date, String owner, String quotation, boolean isNew) {
        Customer customer = customers.requireActive(form.customer());
        String warehouse = QuotationService.blankToNull(form.setWarehouse());
        if (warehouse == null) {
            warehouse = stockSettings.get().defaultWarehouse();
        }
        if (warehouse == null) {
            throw new ValidationError("Indica il magazzino da cui parte la merce");
        }
        warehouses.validateForTransaction(warehouse);
        LocalDate delivery = form.deliveryDate() == null ? date : form.deliveryDate();
        if (delivery.isBefore(date)) {
            throw new ValidationError("La consegna non può essere prima della data dell'ordine");
        }
        List<SalesLines.Line> rows = lines.validate(form.items(), customer, warehouse, date, delivery);
        double net = Money.eur(rows.stream().mapToDouble(SalesLines.Line::amount).sum());
        double taxes = Vat.taxes(SalesLines.amounts(rows));
        double qty = Money.qty(rows.stream().mapToDouble(SalesLines.Line::qty).sum());
        if (isNew) {
            jdbc.sql("""
                            insert into sales_order (name, customer, transaction_date, delivery_date, set_warehouse, quotation, owner)
                            values (:n, :c, :d, :dd, :w, :q, :o)""")
                    .param("n", name).param("c", customer.name()).param("d", date).param("dd", delivery)
                    .param("w", warehouse).param("q", quotation).param("o", owner).update();
        }
        jdbc.sql("""
                        update sales_order set customer = :c, transaction_date = :d, delivery_date = :dd, set_warehouse = :w,
                            customer_po = :po, remarks = :r, total_qty = :q, net_total = :net, total_taxes = :tax,
                            grand_total = :net + :tax, modified = now()
                        where name = :n""")
                .param("n", name).param("c", customer.name()).param("d", date).param("dd", delivery).param("w", warehouse)
                .param("po", QuotationService.blankToNull(form.customerPo()))
                .param("r", QuotationService.blankToNull(form.remarks())).param("q", qty).param("net", net)
                .param("tax", taxes).update();
        jdbc.sql("delete from sales_order_item where parent = :p").param("p", name).update();
        for (SalesLines.Line r : rows) {
            jdbc.sql("""
                            insert into sales_order_item (parent, idx, item_code, item_name, qty, uom, stock_uom,
                                conversion_factor, stock_qty, rate, discount_pct, amount, vat_rate, vat_nature,
                                delivery_date, warehouse, remarks)
                            values (:p, :idx, :item, :itemName, :qty, :uom, :stockUom, :cf, :stockQty, :rate, :disc,
                                :amount, :vat, :nature, :dd, :wh, :remarks)""")
                    .param("p", name).param("idx", r.idx()).param("item", r.itemCode()).param("itemName", r.itemName())
                    .param("qty", r.qty()).param("uom", r.uom()).param("stockUom", r.stockUom()).param("cf", r.cf())
                    .param("stockQty", r.stockQty()).param("rate", r.rate()).param("disc", r.discountPct())
                    .param("amount", r.amount()).param("vat", r.vatRate()).param("nature", r.vatNature())
                    .param("dd", r.deliveryDate()).param("wh", r.warehouse()).param("remarks", r.remarks()).update();
        }
    }

    /** Si elimina solo una bozza. Se veniva da un'offerta, l'offerta torna "inviata". */
    @Transactional
    public void delete(String name) {
        SalesOrder o = get(name);
        requireDraft(o);
        jdbc.sql("delete from sales_order where name = :n").param("n", name).update();
        if (o.quotation() != null) {
            quotations.markOrdered(o.quotation(), false);
        }
    }

    /** Conferma: controlla il fido e impegna la merce. */
    @Transactional
    public SalesOrder submit(String name, String user) {
        SalesOrder o = get(name);
        requireDraft(o);
        customers.checkCreditLimit(customers.get(o.customer()), o.grandTotal(), name);
        jdbc.sql("update sales_order set status = :s, submitted_on = now(), submitted_by = :u, modified = now() where name = :n")
                .param("s", SalesOrder.TO_DELIVER_AND_BILL).param("u", user).param("n", name).update();
        updateStatus(name);
        return get(name);
    }

    /** Chiusura a saldo: quello che resta non si consegna più e non è più impegnato. */
    @Transactional
    public SalesOrder close(String name, String user) {
        SalesOrder o = get(name);
        if (!o.open()) {
            throw new ValidationError("Si chiude solo un ordine confermato e non ancora evaso");
        }
        jdbc.sql("update sales_order set status = 'Closed', closed_on = now(), closed_by = :u, modified = now() where name = :n")
                .param("u", user).param("n", name).update();
        refreshBins(o);
        return get(name);
    }

    @Transactional
    public SalesOrder reopen(String name) {
        SalesOrder o = get(name);
        if (!SalesOrder.CLOSED.equals(o.status())) {
            throw new ValidationError("Si riapre solo un ordine chiuso");
        }
        jdbc.sql("update sales_order set status = :s, closed_on = null, closed_by = null, modified = now() where name = :n")
                .param("s", SalesOrder.TO_DELIVER_AND_BILL).param("n", name).update();
        updateStatus(name);
        return get(name);
    }

    /** Annullamento: solo senza DDT e fatture emessi. */
    @Transactional
    public SalesOrder cancel(String name) {
        SalesOrder o = get(name);
        if (o.draft()) {
            throw new ValidationError("L'ordine è in bozza: si può eliminare");
        }
        if (SalesOrder.CANCELLED.equals(o.status())) {
            throw new ValidationError("L'ordine " + name + " è già annullato");
        }
        Optional<String> linked = jdbc.sql("""
                        select d.name from delivery_note_item r join delivery_note d on d.name = r.parent
                        where r.sales_order = :n and d.status <> 'Cancelled'
                        union all
                        select i.name from sales_invoice_item r join sales_invoice i on i.name = r.parent
                        where r.sales_order = :n and i.status <> 'Cancelled'
                        limit 1""")
                .param("n", name).query(String.class).optional();
        if (linked.isPresent()) {
            throw new ValidationError("L'ordine " + name + " è nel documento " + linked.get()
                    + ": annulla prima quello, oppure chiudi l'ordine a saldo");
        }
        jdbc.sql("update sales_order set status = 'Cancelled', modified = now() where name = :n").param("n", name).update();
        refreshBins(o);
        return get(name);
    }

    /**
     * {@code update_delivery_status} e {@code update_billing_status}: consegnato e fatturato si
     * ricalcolano dai DDT emessi (meno i resi) e dalle fatture emesse (meno le note di credito);
     * poi le percentuali, lo stato e l'impegnato.
     */
    @Transactional
    public void updateStatus(String name) {
        jdbc.sql("""
                        update sales_order_item r set
                            delivered_qty = greatest(round(((
                                select coalesce(sum(case when d.is_return then -x.stock_qty else x.stock_qty end), 0)
                                from delivery_note_item x join delivery_note d on d.name = x.parent
                                where x.so_detail = r.name and d.status in ('To Bill', 'Completed'))
                              + (select coalesce(sum(y.stock_qty), 0)
                                 from sales_invoice_item y join sales_invoice i on i.name = y.parent
                                 where y.so_detail = r.name and y.dn_detail is null and i.status = 'Submitted'
                                   and i.update_stock)
                            ) / r.conversion_factor, 6), 0),
                            billed_qty = greatest(round((
                                select coalesce(sum(case when i.document_type = 'TD04' then -y.stock_qty else y.stock_qty end), 0)
                                from sales_invoice_item y join sales_invoice i on i.name = y.parent
                                where y.so_detail = r.name and i.status = 'Submitted'
                            ) / r.conversion_factor, 6), 0)
                        where r.parent = :n""")
                .param("n", name).update();
        jdbc.sql("""
                        update sales_order o set
                            per_delivered = coalesce((select round(100 * sum(least(r.delivered_qty, r.qty) * r.conversion_factor)
                                                       / nullif(sum(r.stock_qty), 0), 2)
                                                      from sales_order_item r where r.parent = o.name), 0),
                            per_billed = coalesce((select round(100 * sum(least(r.billed_qty, r.qty) * r.rate
                                                    * (1 - r.discount_pct / 100)) / nullif(sum(r.amount), 0), 2)
                                                   from sales_order_item r where r.parent = o.name), 0)
                        where o.name = :n""")
                .param("n", name).update();
        SalesOrder o = get(name);
        if (o.open() || SalesOrder.COMPLETED.equals(o.status())) {
            boolean delivered = o.items().stream().allMatch(i -> i.deliveredQty() >= i.qty() - 1e-9);
            boolean billed = o.items().stream().allMatch(i -> i.billedQty() >= i.qty() - 1e-9)
                    || o.grandTotal() == 0 && delivered;
            String status = delivered && billed ? SalesOrder.COMPLETED
                    : delivered ? SalesOrder.TO_BILL
                    : billed ? SalesOrder.TO_DELIVER
                    : SalesOrder.TO_DELIVER_AND_BILL;
            if (!status.equals(o.status())) {
                jdbc.sql("update sales_order set status = :s, modified = now() where name = :n")
                        .param("s", status).param("n", name).update();
            }
        }
        refreshBins(o);
    }

    void refreshBins(SalesOrder o) {
        Set<ReservedQty.Key> keys = new LinkedHashSet<>();
        o.items().forEach(i -> keys.add(new ReservedQty.Key(i.itemCode(), i.warehouse())));
        reserved.refresh(keys);
    }

    private static void requireDraft(SalesOrder o) {
        if (!o.draft()) {
            throw new ValidationError("L'ordine " + o.name() + " non è più in bozza");
        }
    }
}
