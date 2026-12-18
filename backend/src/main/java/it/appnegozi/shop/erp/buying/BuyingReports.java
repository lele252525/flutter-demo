/*
 * Ispirato a ERPNext (erpnext/accounts/report/accounts_payable; erpnext/buying/report/
 * purchase_order_analysis, item_wise_purchase_history, supplier_wise_purchase; erpnext/stock/
 * reorder_item.py: create_material_request raggruppate per fornitore).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: scadenzario a fasce, ordini in ritardo e proposte d'ordine da sottoscorta e MRP
 * come nella roadmap dell'MVP "SGA".
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.report.PlanningReports;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Report e proposte degli acquisti. */
@Service
public class BuyingReports {

    // ---------- scadenzario ----------

    /** Fattura da pagare. {@code bucket}: overdue, week (entro 7 giorni), month (entro 30), later. */
    public record Payable(String invoice, String supplier, String supplierName, String billNo, LocalDate billDate,
                          LocalDate dueDate, double grandTotal, double outstanding, long daysToDue, String bucket) {
    }

    public record Payables(List<Payable> rows, double overdue, double week, double month, double later,
                           double total, List<SupplierDebt> bySupplier) {
    }

    public record SupplierDebt(String supplier, String supplierName, double outstanding, double overdue, int invoices) {
    }

    // ---------- ordini ----------

    /** Riga d'ordine con merce ancora da ricevere. {@code daysLate} > 0: in ritardo. */
    public record Pending(String purchaseOrder, java.util.UUID purchaseOrderItem, String supplier, String supplierName,
                          LocalDate transactionDate, String itemCode, String itemName, String warehouse, double qty,
                          double receivedQty, double pendingQty, String uom, double pendingStockQty, String stockUom,
                          LocalDate scheduleDate, long daysLate) {
    }

    /** Ricevuto non ancora fatturato. */
    public record ToBill(String purchaseReceipt, String supplier, String supplierName, LocalDate postingDate,
                         String supplierDeliveryNote, String itemCode, String itemName, double qty, String uom,
                         double amount, double billedAmt, double toBill) {
    }

    // ---------- analisi ----------

    public record BySupplier(String supplier, String supplierName, double ordered, double received, double invoiced,
                             double paid, double outstanding) {
    }

    public record ByItem(String itemCode, String itemName, String stockUom, double qty, double amount,
                         double averageRate, Double lastRate, String lastSupplier, LocalDate lastDate) {
    }

    public record PricePoint(LocalDate date, String purchaseReceipt, String supplier, String supplierName, double qty,
                             String stockUom, double rate) {
    }

    // ---------- proposte d'ordine ----------

    /** Cosa ordinare: quantità nell'unità d'acquisto, già arrotondata a confezioni intere e al minimo. */
    public record Proposal(String itemCode, String itemName, String warehouse, String stockUom, double actualQty,
                           double projectedQty, double reorderLevel, double neededStockQty, String supplier,
                           String supplierName, String uom, double conversionFactor, double qty, double rate,
                           double amount, int leadTimeDays, String priceSource) {
    }

    /** Fabbisogno da coprire (dal piano dei fabbisogni): articolo e quantità in unità di magazzino. */
    public record Need(String itemCode, double stockQty) {
    }

    /** Proposta scelta da trasformare in ordine. */
    public record Choice(String itemCode, String warehouse, String supplier, Double qty, String uom) {
    }

    private final JdbcClient jdbc;
    private final PlanningReports planning;
    private final ItemSupplierService itemSuppliers;
    private final SupplierService suppliers;
    private final PurchaseOrderService orders;
    private final StockSettingsRepository stockSettings;
    private final Clock clock;

    public BuyingReports(JdbcClient jdbc, PlanningReports planning, ItemSupplierService itemSuppliers,
                         SupplierService suppliers, PurchaseOrderService orders, StockSettingsRepository stockSettings,
                         Clock clock) {
        this.jdbc = jdbc;
        this.planning = planning;
        this.itemSuppliers = itemSuppliers;
        this.suppliers = suppliers;
        this.orders = orders;
        this.stockSettings = stockSettings;
        this.clock = clock;
    }

    /** Scadenzario: fatture registrate con un residuo, per scadenza, divise a fasce. */
    public Payables payables(String supplier) {
        LocalDate today = LocalDate.now(clock);
        List<Payable> rows = new ArrayList<>();
        jdbc.sql("""
                        select p.name, p.supplier, s.supplier_name, p.bill_no, p.bill_date, p.due_date,
                               p.grand_total::float8 as grand_total, p.outstanding_amount::float8 as outstanding
                        from purchase_invoice p join supplier s on s.name = p.supplier
                        where p.status = 'Submitted' and p.outstanding_amount > 0.005
                          and (cast(:s as text) is null or p.supplier = :s)
                        order by p.due_date, p.name""")
                .param("s", supplier == null || supplier.isBlank() ? null : supplier)
                .query((rs, n) -> {
                    LocalDate due = rs.getObject("due_date", LocalDate.class);
                    long days = ChronoUnit.DAYS.between(today, due);
                    String bucket = days < 0 ? "overdue" : days <= 7 ? "week" : days <= 30 ? "month" : "later";
                    return new Payable(rs.getString("name"), rs.getString("supplier"), rs.getString("supplier_name"),
                            rs.getString("bill_no"), rs.getObject("bill_date", LocalDate.class), due,
                            rs.getDouble("grand_total"), rs.getDouble("outstanding"), days, bucket);
                }).list().forEach(rows::add);
        double overdue = 0, week = 0, month = 0, later = 0;
        Map<String, double[]> bySupplier = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (Payable p : rows) {
            switch (p.bucket()) {
                case "overdue" -> overdue += p.outstanding();
                case "week" -> week += p.outstanding();
                case "month" -> month += p.outstanding();
                default -> later += p.outstanding();
            }
            double[] d = bySupplier.computeIfAbsent(p.supplier(), k -> new double[3]);
            d[0] += p.outstanding();
            if ("overdue".equals(p.bucket())) d[1] += p.outstanding();
            d[2]++;
            names.put(p.supplier(), p.supplierName());
        }
        List<SupplierDebt> debts = new ArrayList<>();
        bySupplier.forEach((k, d) -> debts.add(new SupplierDebt(k, names.get(k), Money.eur(d[0]), Money.eur(d[1]), (int) d[2])));
        debts.sort((a, b) -> Double.compare(b.outstanding(), a.outstanding()));
        return new Payables(rows, Money.eur(overdue), Money.eur(week), Money.eur(month), Money.eur(later),
                Money.eur(overdue + week + month + later), debts);
    }

    /** Merce da ricevere degli ordini confermati; {@code onlyLate}: solo quella in ritardo. */
    public List<Pending> pending(String supplier, String item, boolean onlyLate) {
        LocalDate today = LocalDate.now(clock);
        return jdbc.sql("""
                        select o.name as purchase_order, r.name as purchase_order_item, o.supplier, s.supplier_name,
                               o.transaction_date, r.item_code, r.item_name, r.warehouse, r.qty::float8 as qty,
                               r.received_qty::float8 as received_qty,
                               greatest(r.qty - r.received_qty, 0)::float8 as pending_qty, r.uom,
                               (greatest(r.qty - r.received_qty, 0) * r.conversion_factor)::float8 as pending_stock_qty,
                               r.stock_uom, r.schedule_date,
                               greatest(:today - r.schedule_date, 0)::bigint as days_late
                        from purchase_order_item r
                        join purchase_order o on o.name = r.parent
                        join supplier s on s.name = o.supplier
                        where o.status = 'To Receive' and r.qty > r.received_qty
                          and (cast(:s as text) is null or o.supplier = :s)
                          and (cast(:i as text) is null or r.item_code = :i)
                          and (not :late or r.schedule_date < :today)
                        order by r.schedule_date, o.name, r.idx""")
                .param("today", today).param("s", blankToNull(supplier)).param("i", blankToNull(item))
                .param("late", onlyLate).query(Pending.class).list();
    }

    /** Ricevimenti confermati non ancora fatturati del tutto (al netto dei resi). */
    public List<ToBill> toBill(String supplier) {
        return jdbc.sql("""
                        select p.name as purchase_receipt, p.supplier, s.supplier_name, p.posting_date,
                               p.supplier_delivery_note, r.item_code, r.item_name, (r.qty - r.returned_qty)::float8 as qty,
                               r.uom, ((r.qty - r.returned_qty) * r.rate)::float8 as amount,
                               r.billed_amt::float8 as billed_amt,
                               ((r.qty - r.returned_qty) * r.rate - r.billed_amt)::float8 as to_bill
                        from purchase_receipt_item r
                        join purchase_receipt p on p.name = r.parent
                        join supplier s on s.name = p.supplier
                        where p.status = 'Completed' and not p.is_return
                          and (r.qty - r.returned_qty) * r.rate - r.billed_amt > 0.005
                          and (cast(:s as text) is null or p.supplier = :s)
                        order by p.posting_date, p.name, r.idx""")
                .param("s", blankToNull(supplier)).query(ToBill.class).list();
    }

    /** Acquisti per fornitore nel periodo: ordinato, ricevuto (meno i resi), fatturato, pagato; debito di oggi. */
    public List<BySupplier> bySupplier(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        select s.name as supplier, s.supplier_name,
                               coalesce((select sum(o.net_total) from purchase_order o where o.supplier = s.name
                                   and o.status not in ('Draft', 'Cancelled') and o.transaction_date between :f and :t), 0)::float8
                                   as ordered,
                               coalesce((select sum(case when p.is_return then -p.net_total else p.net_total end)
                                   from purchase_receipt p where p.supplier = s.name and p.status = 'Completed'
                                   and p.posting_date between :f and :t), 0)::float8 as received,
                               coalesce((select sum(i.grand_total) from purchase_invoice i where i.supplier = s.name
                                   and i.status = 'Submitted' and i.bill_date between :f and :t), 0)::float8 as invoiced,
                               coalesce((select sum(y.amount) from supplier_payment y where y.supplier = s.name
                                   and y.payment_date between :f and :t), 0)::float8 as paid,
                               coalesce((select sum(i.outstanding_amount) from purchase_invoice i where i.supplier = s.name
                                   and i.status = 'Submitted'), 0)::float8 as outstanding
                        from supplier s
                        order by 4 desc, 5 desc, lower(s.supplier_name)""")
                .param("f", from).param("t", to).query(BySupplier.class).list()
                .stream().filter(r -> r.ordered() != 0 || r.received() != 0 || r.invoiced() != 0 || r.paid() != 0
                        || r.outstanding() != 0).toList();
    }

    /** Acquisti per articolo nel periodo (ricevuto meno resi), prezzo medio e ultimo prezzo pagato. */
    public List<ByItem> byItem(LocalDate from, LocalDate to, String supplier) {
        return jdbc.sql("""
                        with lines as (
                            select r.item_code, case when p.is_return then -r.stock_qty else r.stock_qty end as q,
                                   case when p.is_return then -r.amount else r.amount end as a
                            from purchase_receipt_item r join purchase_receipt p on p.name = r.parent
                            where p.status = 'Completed' and p.posting_date between :f and :t
                              and (cast(:s as text) is null or p.supplier = :s))
                        select l.item_code, i.item_name, i.stock_uom, sum(l.q)::float8 as qty, sum(l.a)::float8 as amount,
                               (case when sum(l.q) <> 0 then sum(l.a) / sum(l.q) else 0 end)::float8 as average_rate,
                               last.rate as last_rate, last.supplier_name as last_supplier, last.posting_date as last_date
                        from lines l join item i on i.name = l.item_code
                        left join lateral (
                            select (r.rate / r.conversion_factor)::float8 as rate, s.supplier_name, p.posting_date
                            from purchase_receipt_item r join purchase_receipt p on p.name = r.parent
                            join supplier s on s.name = p.supplier
                            where r.item_code = l.item_code and p.status = 'Completed' and not p.is_return
                            order by p.posting_date desc, p.name desc limit 1) last on true
                        group by l.item_code, i.item_name, i.stock_uom, last.rate, last.supplier_name, last.posting_date
                        order by sum(l.a) desc""")
                .param("f", from).param("t", to).param("s", blankToNull(supplier)).query(ByItem.class).list();
    }

    /** Storico dei prezzi pagati per un articolo (per unità di magazzino), dal più recente. */
    public List<PricePoint> priceHistory(String itemCode, int limit) {
        return jdbc.sql("""
                        select p.posting_date as date, p.name as purchase_receipt, p.supplier, s.supplier_name,
                               r.stock_qty::float8 as qty, r.stock_uom, (r.rate / r.conversion_factor)::float8 as rate
                        from purchase_receipt_item r join purchase_receipt p on p.name = r.parent
                        join supplier s on s.name = p.supplier
                        where r.item_code = :i and p.status = 'Completed' and not p.is_return
                        order by p.posting_date desc, p.name desc limit :l""")
                .param("i", itemCode).param("l", Math.min(Math.max(limit, 1), 200)).query(PricePoint.class).list();
    }

    // =====================================================================
    // proposte d'ordine
    // =====================================================================

    /**
     * Proposte dal riordino (articoli da comprare sotto il livello o sotto la scorta di
     * sicurezza), con il fornitore abituale, l'unità e il prezzo d'acquisto.
     */
    public List<Proposal> reorderProposals(String itemGroup, String warehouse) {
        String fallback = stockSettings.get().defaultWarehouse();
        List<Proposal> out = new ArrayList<>();
        for (PlanningReports.ReorderRow r : planning.reorder(itemGroup, warehouse)) {
            if (!"Purchase".equals(r.materialRequestType())) continue;
            out.add(proposal(r.itemCode(), r.itemName(), r.warehouse() != null ? r.warehouse() : fallback,
                    r.stockUom(), r.actualQty(), r.projectedQty(), r.reorderLevel(), r.suggestedQty(), null));
        }
        return out;
    }

    /** Proposte per i fabbisogni indicati (es. le righe "da acquistare" del piano dei fabbisogni). */
    public List<Proposal> proposalsFor(List<Need> needs, String warehouse) {
        String wh = blankToNull(warehouse) == null ? stockSettings.get().defaultWarehouse() : warehouse;
        List<Proposal> out = new ArrayList<>();
        for (Need n : needs) {
            if (n.stockQty() <= 0) continue;
            var row = jdbc.sql("""
                            select i.item_name, i.stock_uom, coalesce(b.actual_qty, 0)::float8, coalesce(b.projected_qty, 0)::float8
                            from item i left join bin b on b.item_code = i.name and b.warehouse = :wh where i.name = :i""")
                    .param("i", n.itemCode()).param("wh", wh)
                    .query((rs, k) -> new Object[]{rs.getString(1), rs.getString(2), rs.getDouble(3), rs.getDouble(4)})
                    .optional().orElseThrow(() -> new ValidationError("L'articolo " + n.itemCode() + " non esiste"));
            out.add(proposal(n.itemCode(), (String) row[0], wh, (String) row[1], (Double) row[2], (Double) row[3], 0,
                    n.stockQty(), null));
        }
        return out;
    }

    private Proposal proposal(String code, String name, String warehouse, String stockUom, double actual,
                              double projected, double level, double needed, String supplier) {
        String sup = supplier != null ? supplier : itemSuppliers.defaultSupplier(code).orElse(null);
        ItemSupplierService.Quote q = itemSuppliers.quote(code, sup, null);
        double cf = q.conversionFactor();
        double qty = Math.ceil(Money.qty(needed / cf) - 1e-9);
        if (cf == 1) qty = Math.max(Money.qty(needed), 0);
        double minInUom = q.minOrderQty() > 0 ? Math.ceil(q.minOrderQty() / cf - 1e-9) : 0;
        if (qty < minInUom) qty = minInUom;
        String supplierName = sup == null ? null : suppliers.find(sup).map(Supplier::supplierName).orElse(sup);
        return new Proposal(code, name, warehouse, stockUom, actual, projected, level, Money.qty(needed), sup,
                supplierName, q.uom(), cf, qty, q.rate(), Money.eur(qty * q.rate()), q.leadTimeDays(), q.source());
    }

    /**
     * Le proposte scelte diventano ordini in bozza: uno per fornitore e magazzino, da
     * controllare e confermare. Restituisce i numeri degli ordini creati.
     */
    @Transactional
    public List<String> createOrders(List<Choice> choices, String owner) {
        Map<String, List<Choice>> groups = new LinkedHashMap<>();
        for (Choice c : choices) {
            if (c == null || c.qty() == null || c.qty() <= 0) continue;
            if (c.supplier() == null || c.supplier().isBlank()) {
                throw new ValidationError("Scegli il fornitore di " + c.itemCode());
            }
            String wh = blankToNull(c.warehouse()) == null ? stockSettings.get().defaultWarehouse() : c.warehouse();
            groups.computeIfAbsent(c.supplier().strip() + "\u0000" + wh, k -> new ArrayList<>()).add(c);
        }
        if (groups.isEmpty()) {
            throw new ValidationError("Scegli almeno un articolo da ordinare, con la quantità");
        }
        List<String> created = new ArrayList<>();
        for (var e : groups.entrySet()) {
            String[] key = e.getKey().split("\u0000");
            List<PurchaseOrder.Row> rows = e.getValue().stream()
                    .map(c -> new PurchaseOrder.Row(c.itemCode(), null, c.qty(), blankToNull(c.uom()), null, null, null,
                            null, key[1], null))
                    .toList();
            created.add(orders.create(new PurchaseOrder.Form(key[0], null, null, key[1], null,
                    "Creato dalle proposte d'ordine", rows), owner).name());
        }
        return created;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
