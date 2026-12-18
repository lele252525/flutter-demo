/*
 * Ispirato a ERPNext (erpnext/accounts/report/accounts_receivable, erpnext/selling/report/
 * sales_analytics, gross_profit, sales_order_analysis). Copyright (c) Frappe Technologies Pvt. Ltd.
 * and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: report ridotti a quello che serve a un negozio: crediti per scadenza, venduto e
 * margine per cliente e per articolo, ordini da consegnare con la disponibilità.
 */
package it.appnegozi.shop.erp.selling;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Report delle vendite. */
@Service
public class SalesReports {

    private final JdbcClient jdbc;
    private final Clock clock;

    public SalesReports(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Fattura da incassare con i giorni di ritardo (negativi: non ancora scaduta). */
    public record Receivable(String name, String customer, String customerName, String documentType,
                             LocalDate postingDate, LocalDate dueDate, double grandTotal, double outstandingAmount,
                             int daysOverdue) {
    }

    /** Crediti per cliente divisi per anzianità della scadenza. */
    public record Aging(String customer, String customerName, double notDue, double days30, double days60,
                        double days90, double over90, double total) {
    }

    /** Venduto di un periodo: fatture meno note di credito, con costo e margine. */
    public record Sales(String key, String label, double qty, double netAmount, double cost, double margin,
                        double marginPct, int invoices) {
    }

    /** Riga d'ordine ancora da consegnare con la giacenza del magazzino. */
    public record ToDeliver(String salesOrder, String customer, String customerName, LocalDate deliveryDate,
                            String itemCode, String itemName, String warehouse, double pendingQty, String uom,
                            double pendingStockQty, double actualQty, boolean late, boolean shortage) {
    }

    /** I numeri della pagina delle vendite. */
    public record Overview(int ordersToDeliver, int lateOrders, int deliveryNotesToBill, int draftInvoices,
                           int notSent, double receivable, double overdue, double monthSales,
                           double monthMargin) {
    }

    public List<Receivable> receivables(String customer) {
        return jdbc.sql("""
                        select i.name, i.customer, c.customer_name, i.document_type, i.posting_date, i.due_date,
                               i.grand_total::float8 as grand_total, i.outstanding_amount::float8 as outstanding_amount,
                               (:today - i.due_date)::int as days_overdue
                        from sales_invoice i join customer c on c.name = i.customer
                        where i.status = 'Submitted' and i.document_type <> 'TD04' and abs(i.outstanding_amount) > 0.005
                          and (cast(:customer as text) is null or i.customer = :customer)
                        order by i.due_date, i.name""")
                .param("today", LocalDate.now(clock)).param("customer", QuotationService.blankToNull(customer))
                .query(Receivable.class).list();
    }

    public List<Aging> aging() {
        return jdbc.sql("""
                        select i.customer, c.customer_name,
                               coalesce(sum(i.outstanding_amount) filter (where i.due_date >= :today), 0)::float8 as not_due,
                               coalesce(sum(i.outstanding_amount) filter (where :today - i.due_date between 1 and 30), 0)::float8 as days30,
                               coalesce(sum(i.outstanding_amount) filter (where :today - i.due_date between 31 and 60), 0)::float8 as days60,
                               coalesce(sum(i.outstanding_amount) filter (where :today - i.due_date between 61 and 90), 0)::float8 as days90,
                               coalesce(sum(i.outstanding_amount) filter (where :today - i.due_date > 90), 0)::float8 as over90,
                               sum(i.outstanding_amount)::float8 as total
                        from sales_invoice i join customer c on c.name = i.customer
                        where i.status = 'Submitted' and i.document_type <> 'TD04' and abs(i.outstanding_amount) > 0.005
                        group by i.customer, c.customer_name
                        order by sum(i.outstanding_amount) desc""")
                .param("today", LocalDate.now(clock)).query(Aging.class).list();
    }

    /** {@code by}: "customer" oppure "item". Le note di credito contano in negativo. */
    public List<Sales> sales(LocalDate from, LocalDate to, String by) {
        boolean byItem = "item".equals(by);
        String key = byItem ? "coalesce(r.item_code, '-')" : "i.customer";
        String label = byItem ? "coalesce(max(t.item_name), max(r.description))" : "max(c.customer_name)";
        return jdbc.sql("""
                        select %s as key, %s as label,
                               sum(case when i.document_type = 'TD04' then -r.qty else r.qty end)::float8 as qty,
                               sum(case when i.document_type = 'TD04' then -r.amount else r.amount end)::float8 as net_amount,
                               sum(case when i.document_type = 'TD04' then -1 else 1 end * r.stock_qty * r.incoming_rate)::float8 as cost,
                               sum(case when i.document_type = 'TD04' then -1 else 1 end
                                   * (r.amount - r.stock_qty * r.incoming_rate))::float8 as margin,
                               case when sum(case when i.document_type = 'TD04' then -r.amount else r.amount end) = 0 then 0
                                    else round((100 * sum(case when i.document_type = 'TD04' then -1 else 1 end
                                                * (r.amount - r.stock_qty * r.incoming_rate))
                                         / sum(case when i.document_type = 'TD04' then -r.amount else r.amount end))::numeric, 1)
                               end::float8 as margin_pct,
                               count(distinct i.name)::int as invoices
                        from sales_invoice_item r join sales_invoice i on i.name = r.parent
                             join customer c on c.name = i.customer left join item t on t.name = r.item_code
                        where i.status = 'Submitted' and i.posting_date between :from and :to
                        group by %s
                        order by 4 desc""".formatted(key, label, key))
                .param("from", from).param("to", to).query(Sales.class).list();
    }

    public List<ToDeliver> toDeliver() {
        return jdbc.sql("""
                        select o.name as sales_order, o.customer, c.customer_name, r.delivery_date, r.item_code, r.item_name,
                               r.warehouse, (r.qty - r.delivered_qty)::float8 as pending_qty, r.uom,
                               ((r.qty - r.delivered_qty) * r.conversion_factor)::float8 as pending_stock_qty,
                               coalesce(b.actual_qty, 0)::float8 as actual_qty,
                               (r.delivery_date < :today) as late,
                               (coalesce(b.actual_qty, 0) < (r.qty - r.delivered_qty) * r.conversion_factor) as shortage
                        from sales_order_item r join sales_order o on o.name = r.parent
                             join customer c on c.name = o.customer
                             left join bin b on b.item_code = r.item_code and b.warehouse = r.warehouse
                        where o.status in ('To Deliver and Bill', 'To Deliver') and r.delivered_qty < r.qty
                        order by r.delivery_date, o.name, r.idx""")
                .param("today", LocalDate.now(clock)).query(ToDeliver.class).list();
    }

    public Overview overview() {
        LocalDate today = LocalDate.now(clock);
        return jdbc.sql("""
                        select (select count(*) from sales_order where status in ('To Deliver and Bill', 'To Deliver'))::int
                                   as orders_to_deliver,
                               (select count(*) from sales_order where status in ('To Deliver and Bill', 'To Deliver')
                                  and delivery_date < :today)::int as late_orders,
                               (select count(*) from delivery_note where status = 'To Bill')::int as delivery_notes_to_bill,
                               (select count(*) from sales_invoice where status = 'Draft')::int as draft_invoices,
                               (select count(*) from sales_invoice where status = 'Submitted' and sdi_sent_on is null)::int
                                   as not_sent,
                               coalesce((select sum(outstanding_amount) from sales_invoice
                                         where status = 'Submitted' and document_type <> 'TD04'), 0)::float8 as receivable,
                               coalesce((select sum(outstanding_amount) from sales_invoice where status = 'Submitted'
                                           and document_type <> 'TD04' and outstanding_amount > 0
                                           and due_date < :today), 0)::float8 as overdue,
                               coalesce((select sum(case when document_type = 'TD04' then -net_total else net_total end)
                                         from sales_invoice where status = 'Submitted' and posting_date >= :month), 0)::float8
                                   as month_sales,
                               coalesce((select sum(case when document_type = 'TD04' then -(net_total - total_cost)
                                                         else net_total - total_cost end)
                                         from sales_invoice where status = 'Submitted' and posting_date >= :month), 0)::float8
                                   as month_margin""")
                .param("today", today).param("month", today.withDayOfMonth(1)).query(Overview.class).single();
    }
}
