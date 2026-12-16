/*
 * Tradotto da ERPNext (erpnext/stock/reorder_item.py: _reorder_item / get_item_warehouse_projected_qty;
 * erpnext/stock/report/stock_projected_qty; erpnext/stock/report/stock_ageing: FIFOSlots,
 * get_average_age, get_range_age). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java/SQL; il riordino è un elenco di proposte (le richieste di
 * materiale arrivano con gli acquisti); l'anzianità usa il saldo di ogni voce, così vale
 * anche per gli inventari.
 */
package it.appnegozi.shop.erp.stock.report;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static it.appnegozi.shop.erp.core.Flt.CURRENCY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.QTY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;

/** Report per decidere cosa riordinare e cosa è fermo da troppo. */
@Service
public class PlanningReports {

    /**
     * Proposta di riordino. {@code warehouse} null = scorta di sicurezza su tutti i magazzini.
     * {@code suggestedQty}: quanto ordinare, nell'unità di magazzino.
     */
    public record ReorderRow(String itemCode, String itemName, String warehouse, String stockUom, double actualQty,
                             double projectedQty, double reorderLevel, double reorderQty, double suggestedQty,
                             String materialRequestType, int leadTimeDays, double minOrderQty) {
    }

    /** Quantità per articolo e magazzino (Stock Projected Qty). */
    public record ProjectedRow(String itemCode, String itemName, String itemGroup, String warehouse, String stockUom,
                               double actualQty, double orderedQty, double indentedQty, double plannedQty,
                               double reservedQty, double reservedQtyForProduction, double projectedQty,
                               Double reorderLevel, Double reorderQty, double shortageQty) {
    }

    /** Anzianità della merce in un magazzino: quanta da 0-30, 31-60, 61-90 e oltre 90 giorni. */
    public record AgeingRow(String itemCode, String itemName, String itemGroup, String warehouse, String stockUom,
                            double qty, double value, double averageAge, LocalDate oldestDate, double range1,
                            double range2, double range3, double range4) {
    }

    private final JdbcClient jdbc;
    private final Clock clock;

    public PlanningReports(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * {@code _reorder_item}: quando la quantità prevista scende sotto il livello di riordino si
     * propone il più grande tra la quantità di riordino e quello che manca; mai meno della
     * quantità minima d'ordine. Gli articoli senza livelli ma con scorta di sicurezza contano
     * su tutti i magazzini.
     */
    public List<ReorderRow> reorder(String itemGroup, String warehouse) {
        List<ReorderRow> rows = new ArrayList<>(jdbc.sql("""
                        select i.item_code, i.item_name, r.warehouse, i.stock_uom,
                               coalesce(b.actual_qty, 0)::float8 as actual_qty,
                               coalesce(b.projected_qty, 0)::float8 as projected_qty,
                               r.warehouse_reorder_level::float8 as reorder_level,
                               r.warehouse_reorder_qty::float8 as reorder_qty, 0::float8 as suggested_qty,
                               r.material_request_type, i.lead_time_days, i.min_order_qty::float8 as min_order_qty
                        from item_reorder r
                        join item i on i.name = r.parent
                        left join bin b on b.item_code = r.parent and b.warehouse = r.warehouse
                        where not i.disabled and coalesce(b.projected_qty, 0) < r.warehouse_reorder_level
                          and (cast(:wh as text) is null or r.warehouse in (
                               select c.name from warehouse c, warehouse p
                               where p.name = :wh and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                        union all
                        select i.item_code, i.item_name, null, i.stock_uom,
                               coalesce(sum(b.actual_qty), 0)::float8, coalesce(sum(b.projected_qty), 0)::float8,
                               i.safety_stock::float8, 0::float8, 0::float8, 'Purchase', i.lead_time_days,
                               i.min_order_qty::float8
                        from item i left join bin b on b.item_code = i.name
                        where not i.disabled and not i.has_variants and i.safety_stock > 0
                          and not exists (select 1 from item_reorder r where r.parent = i.name)
                          and cast(:wh as text) is null
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                        group by i.name
                        having coalesce(sum(b.projected_qty), 0) < i.safety_stock
                        order by 2, 3 nulls first""")
                .param("wh", blank(warehouse) ? null : warehouse).param("grp", blank(itemGroup) ? null : itemGroup)
                .query(ReorderRow.class).list());
        List<ReorderRow> result = new ArrayList<>();
        for (ReorderRow r : rows) {
            double deficiency = flt(r.reorderLevel() - r.projectedQty(), QTY_PRECISION);
            double qty = Math.max(r.reorderQty(), deficiency);
            if (qty < r.minOrderQty()) {
                qty = r.minOrderQty();
            }
            result.add(new ReorderRow(r.itemCode(), r.itemName(), r.warehouse(), r.stockUom(), r.actualQty(),
                    r.projectedQty(), r.reorderLevel(), r.reorderQty(), flt(qty, QTY_PRECISION),
                    r.materialRequestType(), r.leadTimeDays(), r.minOrderQty()));
        }
        return result;
    }

    /** {@code stock_projected_qty}: tutte le quantità del Bin, con il livello di riordino e quanto manca. */
    public List<ProjectedRow> projected(String itemCode, String itemGroup, String warehouse, boolean onlyShortage) {
        return jdbc.sql("""
                        select i.item_code, i.item_name, i.item_group, b.warehouse, i.stock_uom,
                               b.actual_qty::float8, b.ordered_qty::float8, b.indented_qty::float8,
                               b.planned_qty::float8, b.reserved_qty::float8,
                               b.reserved_qty_for_production::float8, b.projected_qty::float8,
                               r.warehouse_reorder_level::float8 as reorder_level,
                               r.warehouse_reorder_qty::float8 as reorder_qty,
                               greatest(coalesce(r.warehouse_reorder_level, 0) - b.projected_qty, 0)::float8 as shortage_qty
                        from bin b
                        join item i on i.name = b.item_code
                        left join item_reorder r on r.parent = b.item_code and r.warehouse = b.warehouse
                        where (cast(:item as text) is null or b.item_code = :item)
                          and (cast(:wh as text) is null or b.warehouse in (
                               select c.name from warehouse c, warehouse p
                               where p.name = :wh and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (b.actual_qty <> 0 or b.ordered_qty <> 0 or b.reserved_qty <> 0 or b.planned_qty <> 0
                               or b.reserved_qty_for_production <> 0 or b.indented_qty <> 0 or r.parent is not null)
                          and (not :short or b.projected_qty < coalesce(r.warehouse_reorder_level, 0))
                        order by lower(i.item_name), b.warehouse""")
                .param("item", blank(itemCode) ? null : itemCode).param("wh", blank(warehouse) ? null : warehouse)
                .param("grp", blank(itemGroup) ? null : itemGroup).param("short", onlyShortage)
                .query(ProjectedRow.class).list();
    }

    /**
     * {@code stock_ageing} (FIFOSlots): si ripercorre il registro di ogni articolo e magazzino;
     * ogni entrata è uno "strato" con la sua data, le uscite consumano gli strati più vecchi.
     * Quello che resta dice da quanto tempo la merce è ferma.
     */
    public List<AgeingRow> ageing(LocalDate toDate, String itemGroup, String warehouse, int range1, int range2,
                                  int range3) {
        LocalDate to = toDate != null ? toDate : LocalDate.now(clock);
        record Sle(String item, String itemName, String group, String wh, String uom, LocalDate date, double after,
                   double rate) {
        }
        List<Sle> entries = jdbc.sql("""
                        select sle.item_code, i.item_name, i.item_group, sle.warehouse, i.stock_uom, sle.posting_date,
                               sle.qty_after_transaction::float8, sle.valuation_rate::float8
                        from stock_ledger_entry sle join item i on i.name = sle.item_code
                        where not sle.is_cancelled and sle.posting_date <= :to and i.is_stock_item
                          and (cast(:wh as text) is null or sle.warehouse in (
                               select c.name from warehouse c, warehouse p
                               where p.name = :wh and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                        order by lower(i.item_name), sle.item_code, sle.warehouse, sle.posting_datetime, sle.creation""")
                .param("to", to).param("wh", blank(warehouse) ? null : warehouse)
                .param("grp", blank(itemGroup) ? null : itemGroup)
                .query((rs, n) -> new Sle(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getObject(6, LocalDate.class), rs.getDouble(7), rs.getDouble(8)))
                .list();

        Map<String, List<Sle>> byKey = new LinkedHashMap<>();
        for (Sle e : entries) {
            byKey.computeIfAbsent(e.item() + "\u0000" + e.wh(), k -> new ArrayList<>()).add(e);
        }
        List<AgeingRow> result = new ArrayList<>();
        for (List<Sle> list : byKey.values()) {
            Deque<double[]> slots = new ArrayDeque<>(); // [qty, epochDay]
            double previous = 0;
            for (Sle e : list) {
                double change = flt(e.after() - previous, QTY_PRECISION);
                previous = e.after();
                if (change > 0) {
                    slots.addLast(new double[]{change, e.date().toEpochDay()});
                } else {
                    double toTake = -change;
                    while (toTake > 0 && !slots.isEmpty()) {
                        double[] first = slots.peekFirst();
                        if (first[0] <= toTake) {
                            toTake = flt(toTake - first[0], QTY_PRECISION);
                            slots.pollFirst();
                        } else {
                            first[0] = flt(first[0] - toTake, QTY_PRECISION);
                            toTake = 0;
                        }
                    }
                }
            }
            Sle last = list.getLast();
            double qty = flt(last.after(), QTY_PRECISION);
            if (qty <= 0 || slots.isEmpty()) continue;
            double[] buckets = new double[4];
            double weighted = 0;
            double total = 0;
            for (double[] slot : slots) {
                long age = ChronoUnit.DAYS.between(LocalDate.ofEpochDay((long) slot[1]), to);
                weighted += slot[0] * age;
                total += slot[0];
                int bucket = age <= range1 ? 0 : age <= range2 ? 1 : age <= range3 ? 2 : 3;
                buckets[bucket] += slot[0];
            }
            result.add(new AgeingRow(last.item(), last.itemName(), last.group(), last.wh(), last.uom(), qty,
                    flt(qty * last.rate(), CURRENCY_PRECISION), total == 0 ? 0 : flt(weighted / total, 1),
                    LocalDate.ofEpochDay((long) slots.peekFirst()[1]), flt(buckets[0], QTY_PRECISION),
                    flt(buckets[1], QTY_PRECISION), flt(buckets[2], QTY_PRECISION), flt(buckets[3], QTY_PRECISION)));
        }
        result.sort((a, b) -> Double.compare(b.averageAge(), a.averageAge()));
        return result;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
