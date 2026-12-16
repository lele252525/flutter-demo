package it.appnegozi.shop.erp.manufacturing;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * I dati degli articoli che servono ai calcoli della distinta, letti una volta per calcolo:
 * categoria (gruppo nell'albero, con percorso e macrocategoria), costo di riferimento,
 * giacenza e impegnato.
 */
@Component
public class ItemFacts {

    public static final String VALUATION_RATE = "Valuation Rate";
    public static final String LAST_PURCHASE_RATE = "Last Purchase Rate";
    public static final String ITEM_COST = "Item Cost";
    public static final List<String> COST_BASES = List.of(VALUATION_RATE, LAST_PURCHASE_RATE, ITEM_COST);

    /** Articolo per i calcoli. {@code itemCost}: il costo d'acquisto scritto nell'articolo. */
    public record Fact(String code, String name, String itemGroup, String stockUom, boolean stockItem,
                       boolean planning, boolean template, boolean disabled, double itemCost, int leadTimeDays,
                       double minOrderQty, double safetyStock) {
    }

    /** Categoria = gruppo di articoli. La macrocategoria è il gruppo sotto la radice. */
    public record Category(String group, String path, String macro, String macroPath) {
        public static final Category NONE = new Category(null, null, null, null);
    }

    private record GroupRow(String name, String parentItemGroup) {
    }

    private final JdbcClient jdbc;

    public ItemFacts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public String costBasis() {
        return jdbc.sql("select bom_cost_basis from stock_settings").query(String.class).optional()
                .orElse(VALUATION_RATE);
    }

    public void saveCostBasis(String basis) {
        if (!COST_BASES.contains(basis)) {
            throw new it.appnegozi.shop.erp.core.ValidationError("Origine del costo dei materiali non valida: " + basis);
        }
        jdbc.sql("update stock_settings set bom_cost_basis = :b").param("b", basis).update();
    }

    /** Una sessione di calcolo: legge ogni cosa al massimo una volta. */
    public Session session() {
        return new Session();
    }

    public class Session {

        private final Map<String, Fact> facts = new HashMap<>();
        private final Map<String, Double> costs = new HashMap<>();
        private final Map<String, Category> categories = new HashMap<>();
        private Map<String, String> parents;
        private String root;
        private final String basis = costBasis();

        public Fact fact(String code) {
            return facts.computeIfAbsent(code, c -> jdbc.sql("""
                            select item_code as code, item_name as name, item_group, stock_uom,
                                   is_stock_item as stock_item, is_planning_item as planning, has_variants as template,
                                   disabled, valuation_rate::float8 as item_cost, coalesce(lead_time_days, 0) as lead_time_days,
                                   coalesce(min_order_qty, 0)::float8 as min_order_qty,
                                   coalesce(safety_stock, 0)::float8 as safety_stock
                            from item where name = :c""")
                    .param("c", c).query(Fact.class).optional()
                    .orElseThrow(() -> new it.appnegozi.shop.erp.core.ValidationError("L'articolo " + c + " non esiste")));
        }

        /** Costo di riferimento di un materiale acquistato, secondo le impostazioni. */
        public double cost(String code) {
            return costs.computeIfAbsent(code, c -> {
                double itemCost = fact(c).itemCost();
                double value = switch (basis) {
                    case ITEM_COST -> itemCost;
                    case LAST_PURCHASE_RATE -> jdbc.sql("""
                                    select sle.incoming_rate::float8 from stock_ledger_entry sle
                                    join stock_entry se on se.name = sle.voucher_no and sle.voucher_type = 'Stock Entry'
                                    where sle.item_code = :c and sle.actual_qty > 0 and not sle.is_cancelled
                                      and se.purpose = 'Material Receipt'
                                    order by sle.posting_date desc, sle.posting_time desc, sle.creation desc limit 1""")
                            .param("c", c).query(Double.class).optional().orElse(0.0);
                    default -> jdbc.sql("""
                                    select case when sum(actual_qty) > 0 then sum(stock_value) / sum(actual_qty) else 0 end::float8
                                    from bin where item_code = :c""")
                            .param("c", c).query(Double.class).optional().orElse(0.0);
                };
                return Calc.qty(value > 0 ? value : itemCost);
            });
        }

        public Category category(String code) {
            String group = fact(code).itemGroup();
            return categories.computeIfAbsent(group, this::categoryOfGroup);
        }

        private Category categoryOfGroup(String group) {
            loadGroups();
            if (group == null || group.equals(root)) {
                return Category.NONE;
            }
            List<String> chain = new ArrayList<>();
            String g = group;
            int guard = 0;
            while (g != null && !g.equals(root) && guard++ < 50) {
                chain.addFirst(g);
                g = parents.get(g);
            }
            return new Category(group, String.join(" › ", chain), chain.getFirst(), chain.getFirst());
        }

        private void loadGroups() {
            if (parents != null) return;
            parents = new HashMap<>();
            for (GroupRow r : jdbc.sql("select name, parent_item_group from item_group").query(GroupRow.class).list()) {
                parents.put(r.name(), r.parentItemGroup());
                if (r.parentItemGroup() == null) root = r.name();
            }
        }

        /** Gruppo e tutti i suoi antenati: per filtrare un ramo dell'albero. */
        public boolean inBranch(String code, String branch) {
            loadGroups();
            String g = fact(code).itemGroup();
            int guard = 0;
            while (g != null && guard++ < 50) {
                if (g.equals(branch)) return true;
                g = parents.get(g);
            }
            return false;
        }

        /** Giacenza nel magazzino (con i sotto-magazzini) o in tutti se {@code warehouse} è vuoto. */
        public double stock(String code, String warehouse) {
            return jdbc.sql("""
                            select coalesce(sum(b.actual_qty), 0)::float8 from bin b
                            where b.item_code = :c and (cast(:wh as text) is null or b.warehouse in (
                                select w.name from warehouse w, warehouse p
                                where p.name = :wh and w.lft >= p.lft and w.rgt <= p.rgt))""")
                    .param("c", code).param("wh", warehouse).query(Double.class).single();
        }

        /** Impegnato per ordini clienti e per la produzione. */
        public double reserved(String code, String warehouse) {
            return jdbc.sql("""
                            select coalesce(sum(b.reserved_qty + b.reserved_qty_for_production), 0)::float8 from bin b
                            where b.item_code = :c and (cast(:wh as text) is null or b.warehouse in (
                                select w.name from warehouse w, warehouse p
                                where p.name = :wh and w.lft >= p.lft and w.rgt <= p.rgt))""")
                    .param("c", code).param("wh", warehouse).query(Double.class).single();
        }
    }
}
