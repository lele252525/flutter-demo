package it.appnegozi.shop.erp.manufacturing;

import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Analisi su tutte le distinte rilasciate (dall'MVP "SGA"): livelli dei codici, implosione,
 * analisi prima di eliminare, distinte uguali, piano dei fabbisogni, controllo dei cicli.
 */
@Service
public class BomStructure {

    private final BomRepository boms;
    private final BomCalculator calculator;

    public BomStructure(BomRepository boms, BomCalculator calculator) {
        this.boms = boms;
        this.calculator = calculator;
    }

    /** Legame padre → figlio di una distinta rilasciata (vista di produzione). */
    private record Edge(String parent, String child, double qty, boolean conditioned) {
    }

    /** Grafo delle distinte rilasciate, vista di produzione o tutte le viste. */
    private final class Graph {
        final Map<String, List<Edge>> down = new LinkedHashMap<>();
        final Map<String, List<Edge>> up = new LinkedHashMap<>();
        final Map<String, Bom> bomOf = new HashMap<>();

        Graph(boolean productionOnly) {
            for (String[] pair : boms.released()) {
                Bom bom = boms.find(pair[1]).orElseThrow();
                bomOf.put(bom.item(), bom);
                for (Bom.Row r : bom.items()) {
                    if (productionOnly && !BomResolver.inView(r, Bom.VIEW_PRODUCTION)) continue;
                    double value = r.parameter() == null ? 1 : bom.parameters().stream()
                            .filter(p -> p.code().equals(r.parameter())).findFirst()
                            .map(p -> p.defaultValue() == null ? 1.0 : p.defaultValue()).orElse(1.0);
                    Edge e = new Edge(bom.item(), r.itemCode(), r.effectiveQty(value), r.conditioned());
                    down.computeIfAbsent(bom.item(), k -> new ArrayList<>()).add(e);
                    up.computeIfAbsent(r.itemCode(), k -> new ArrayList<>()).add(e);
                }
            }
        }

        Set<String> codes() {
            Set<String> all = new LinkedHashSet<>(down.keySet());
            all.addAll(up.keySet());
            return all;
        }

        /** Livello basso: 0 se non è componente di niente, altrimenti 1 + il livello più profondo dei padri. */
        Map<String, Integer> lowLevels() {
            Map<String, Integer> levels = new HashMap<>();
            for (String code : codes()) level(code, levels, 0);
            return levels;
        }

        private int level(String code, Map<String, Integer> memo, int depth) {
            Integer known = memo.get(code);
            if (known != null) return known;
            if (depth > BomCalculator.MAX_DEPTH) {
                throw new ValidationError("Riferimento circolare tra le distinte rilasciate intorno a " + code);
            }
            int l = 0;
            for (Edge e : up.getOrDefault(code, List.of())) l = Math.max(l, level(e.parent(), memo, depth + 1) + 1);
            memo.put(code, l);
            return l;
        }
    }

    // =====================================================================
    // livelli dei codici
    // =====================================================================

    public record LowLevel(String itemCode, String itemName, int level, boolean hasBom, boolean phantom, int parents) {
    }

    public List<LowLevel> lowLevelCodes() {
        Graph g = new Graph(true);
        ItemFacts.Session facts = calculator.context(Configuration.production()).facts;
        Map<String, Integer> levels = g.lowLevels();
        List<LowLevel> out = new ArrayList<>();
        for (String code : g.codes()) {
            ItemFacts.Fact f = facts.fact(code);
            boolean hasBom = g.bomOf.containsKey(code);
            int parents = (int) g.up.getOrDefault(code, List.of()).stream().map(Edge::parent).distinct().count();
            out.add(new LowLevel(code, f.name(), levels.get(code), hasBom, hasBom && !f.stockItem() && !f.planning(),
                    parents));
        }
        out.sort(Comparator.comparingInt(LowLevel::level).thenComparing(LowLevel::itemCode));
        return out;
    }

    // =====================================================================
    // implosione
    // =====================================================================

    public record Ancestor(String itemCode, String itemName, int level, double qtyPerUnit, boolean direct,
                           boolean conditioned) {
    }

    /** In cosa finisce un articolo: ogni antenato con la quantità contenuta in 1 pezzo, sommata su tutti i percorsi. */
    public List<Ancestor> implosion(String itemCode) {
        Graph g = new Graph(true);
        ItemFacts.Session facts = calculator.context(Configuration.production()).facts;
        Map<String, double[]> acc = new LinkedHashMap<>();   // [quantità, livello, condizionata, diretto]
        climb(g, itemCode, 1, 1, false, acc, 0);
        List<Ancestor> out = new ArrayList<>();
        for (var e : acc.entrySet()) {
            out.add(new Ancestor(e.getKey(), facts.fact(e.getKey()).name(), (int) e.getValue()[1],
                    Calc.qty(e.getValue()[0]), e.getValue()[3] > 0, e.getValue()[2] > 0));
        }
        out.sort(Comparator.comparingInt(Ancestor::level).thenComparing(Ancestor::itemCode));
        return out;
    }

    private void climb(Graph g, String code, double qty, int level, boolean conditioned, Map<String, double[]> acc,
                       int depth) {
        if (depth > BomCalculator.MAX_DEPTH) {
            throw new ValidationError("Riferimento circolare tra le distinte rilasciate intorno a " + code);
        }
        for (Edge e : g.up.getOrDefault(code, List.of())) {
            double q = qty * e.qty();
            boolean c = conditioned || e.conditioned();
            acc.merge(e.parent(), new double[]{q, level, c ? 1 : 0, level == 1 ? 1 : 0},
                    (a, b) -> new double[]{a[0] + b[0], Math.max(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])});
            climb(g, e.parent(), q, level + 1, c, acc, depth + 1);
        }
    }

    // =====================================================================
    // prima di eliminare
    // =====================================================================

    public record Exclusive(String itemCode, String itemName, double qty, double stock, boolean hasBom) {
    }

    public record DeletionAnalysis(String itemCode, List<BomRepository.Usage> usedIn, List<Exclusive> exclusive) {
    }

    /**
     * Dove si usa l'articolo e quali suoi componenti (a tutti i livelli) servono solo a lui:
     * sparirebbero dall'uso eliminandolo.
     */
    public DeletionAnalysis deletionAnalysis(String itemCode) {
        Graph all = new Graph(false);
        Graph production = new Graph(true);
        ItemFacts.Session facts = calculator.context(Configuration.production()).facts;
        Set<String> descendants = new LinkedHashSet<>();
        collectDown(all, itemCode, descendants, 0);
        Map<String, Integer> levels = all.lowLevels();
        List<String> ordered = new ArrayList<>(descendants);
        ordered.sort(Comparator.comparingInt((String c) -> levels.getOrDefault(c, 0)).thenComparing(c -> c));

        Map<String, Double> exclusiveQty = new LinkedHashMap<>();
        for (String c : ordered) {
            boolean exclusive = all.up.getOrDefault(c, List.of()).stream()
                    .allMatch(e -> e.parent().equals(itemCode) || exclusiveQty.containsKey(e.parent()));
            if (!exclusive) continue;
            double q = 0;
            for (Edge e : production.up.getOrDefault(c, List.of())) {
                if (e.parent().equals(itemCode)) q += e.qty();
                else if (exclusiveQty.containsKey(e.parent())) q += e.qty() * exclusiveQty.get(e.parent());
            }
            exclusiveQty.put(c, q);
        }
        List<Exclusive> exclusive = exclusiveQty.entrySet().stream()
                .map(e -> new Exclusive(e.getKey(), facts.fact(e.getKey()).name(), Calc.qty(e.getValue()),
                        Calc.qty(facts.stock(e.getKey(), null)), all.bomOf.containsKey(e.getKey())))
                .toList();
        return new DeletionAnalysis(itemCode, boms.whereUsed(itemCode), exclusive);
    }

    private void collectDown(Graph g, String code, Set<String> out, int depth) {
        if (depth > BomCalculator.MAX_DEPTH) return;
        for (Edge e : g.down.getOrDefault(code, List.of())) {
            if (out.add(e.child())) collectDown(g, e.child(), out, depth + 1);
        }
    }

    // =====================================================================
    // distinte uguali
    // =====================================================================

    public record DuplicateBom(String bom, String item, String itemName, int components) {
    }

    public record DuplicateGroup(List<DuplicateBom> boms) {
    }

    /** Distinte rilasciate con gli stessi componenti, quantità e condizioni (in qualsiasi ordine). */
    public List<DuplicateGroup> duplicates() {
        Map<String, List<DuplicateBom>> bySignature = new LinkedHashMap<>();
        for (String[] pair : boms.released()) {
            Bom bom = boms.find(pair[1]).orElseThrow();
            List<String> parts = new ArrayList<>();
            for (Bom.Row r : bom.items()) {
                parts.add(r.itemCode() + "|" + BigDecimal.valueOf(r.effectiveQty()).stripTrailingZeros().toPlainString()
                        + "|" + r.bomView() + "|" + r.variantGroup() + "|" + r.isOptional() + "|" + r.parameter());
            }
            parts.sort(null);
            bySignature.computeIfAbsent(String.join(";", parts), k -> new ArrayList<>())
                    .add(new DuplicateBom(bom.name(), bom.item(), bom.itemName(), bom.items().size()));
        }
        return bySignature.values().stream().filter(l -> l.size() > 1)
                .map(l -> new DuplicateGroup(l.stream().sorted(Comparator.comparing(DuplicateBom::item)).toList()))
                .toList();
    }

    // =====================================================================
    // controllo dei cicli
    // =====================================================================

    /**
     * Un componente non può essere il padre stesso, né contenere il padre (a qualsiasi
     * livello) nella sua distinta rilasciata.
     */
    public void checkCycle(String parent, String component) {
        if (parent.equals(component)) {
            throw new ValidationError(component + " non può essere componente di sé stesso");
        }
        if (contains(component, parent, new HashSet<>(), 0)) {
            throw new ValidationError("Riferimento circolare: " + component + " contiene già " + parent);
        }
    }

    private boolean contains(String item, String target, Set<String> seen, int depth) {
        if (depth > BomCalculator.MAX_DEPTH) return true;
        if (!seen.add(item)) return false;
        Optional<Bom> bom = boms.releasedOf(item).flatMap(boms::find);
        if (bom.isEmpty()) return false;
        for (Bom.Row r : bom.get().items()) {
            if (r.itemCode().equals(target) || contains(r.itemCode(), target, seen, depth + 1)) return true;
        }
        return false;
    }

    // =====================================================================
    // piano dei fabbisogni
    // =====================================================================

    public record Demand(String itemCode, double qty) {
    }

    public record PlanLine(String itemCode, String itemName, String stockUom, int level, String action, double gross,
                           Double stock, Double reserved, Double safetyStock, Double available, double net,
                           double suggestedOrder, double lot, int leadTimeDays, String category, String categoryPath) {
    }

    /**
     * Piano dei fabbisogni (MRP semplice): domanda indipendente, esplosa per livello basso
     * con le distinte rilasciate (configurazione predefinita). Per i codici di magazzino:
     * disponibile = giacenza − impegnato − scorta di sicurezza (secondo le opzioni), netto =
     * lordo − disponibile, ordine suggerito arrotondato al lotto (quantità minima d'ordine).
     */
    public List<PlanLine> plan(List<Demand> demand, String warehouse, boolean net, boolean subtractReserved,
                               boolean subtractSafety) {
        if (demand == null || demand.isEmpty()) {
            throw new ValidationError("Indica almeno un articolo da produrre o comprare");
        }
        BomCalculator.Ctx ctx = calculator.context(Configuration.production());
        Map<String, Double> gross = new LinkedHashMap<>();
        Set<String> codes = new LinkedHashSet<>();
        for (Demand d : demand) {
            if (d.qty() <= 0) throw new ValidationError("La quantità di " + d.itemCode() + " deve essere maggiore di zero");
            ItemFacts.Fact f = ctx.facts.fact(d.itemCode());
            if (!f.stockItem() && !f.planning() && ctx.releasedBom(f.code()).isEmpty()) {
                throw new ValidationError(f.code() + " è un servizio: non entra nel piano");
            }
            gross.merge(f.code(), d.qty(), Double::sum);
            reach(ctx, f.code(), codes, 0);
        }
        // livelli bassi sui soli codici coinvolti
        Map<String, Integer> levels = new HashMap<>();
        for (String c : codes) planLevel(ctx, c, codes, levels, 0);
        List<String> ordered = new ArrayList<>(codes);
        ordered.sort(Comparator.comparingInt((String c) -> levels.get(c)).thenComparing(c -> c));

        List<PlanLine> out = new ArrayList<>();
        for (String code : ordered) {
            ItemFacts.Fact f = ctx.facts.fact(code);
            Optional<Bom> bom = ctx.releasedBom(code);
            boolean phantom = bom.isPresent() && !f.stockItem() && !f.planning();
            String action = f.planning() ? BomCalculator.PLANNING : phantom ? BomCalculator.PHANTOM
                    : bom.isPresent() ? BomCalculator.MAKE : BomCalculator.BUY;
            double g = Calc.qty(gross.getOrDefault(code, 0.0));
            Double stock = null, reserved = null, safety = null, available = null;
            double netQty = g;
            if (f.stockItem()) {
                stock = Calc.qty(ctx.facts.stock(code, warehouse));
                reserved = Calc.qty(ctx.facts.reserved(code, warehouse));
                safety = f.safetyStock();
                available = stock - (subtractReserved ? reserved : 0) - (subtractSafety ? safety : 0);
                if (net) netQty = Math.max(0, g - available);
                available = Calc.qty(available);
            }
            netQty = Calc.qty(netQty);
            double lot = f.minOrderQty();
            double order = netQty;
            if ((BomCalculator.MAKE.equals(action) || BomCalculator.BUY.equals(action)) && lot > 0 && netQty > 0) {
                order = Math.ceil(netQty / lot - 1e-9) * lot;
            }
            order = Calc.qty(order);
            double exploded = (BomCalculator.MAKE.equals(action) || BomCalculator.BUY.equals(action)) ? order : netQty;
            if (bom.isPresent() && exploded > 0) {
                for (BomResolver.Active a : ctx.resolver.active(bom.get())) {
                    gross.merge(a.row().itemCode(), a.effectiveQty() * exploded, Double::sum);
                }
            }
            ItemFacts.Category c = ctx.facts.category(code);
            out.add(new PlanLine(code, f.name(), f.stockUom(), levels.get(code), action, g, stock, reserved, safety,
                    available, netQty, BomCalculator.MAKE.equals(action) || BomCalculator.BUY.equals(action) ? order : 0,
                    lot, f.leadTimeDays(), c.group(), c.path()));
        }
        return out;
    }

    private void reach(BomCalculator.Ctx ctx, String code, Set<String> codes, int depth) {
        if (depth > BomCalculator.MAX_DEPTH) {
            throw new ValidationError("Riferimento circolare nelle distinte di " + code);
        }
        codes.add(code);
        ctx.releasedBom(code).ifPresent(b -> {
            for (BomResolver.Active a : ctx.resolver.active(b)) reach(ctx, a.row().itemCode(), codes, depth + 1);
        });
    }

    private int planLevel(BomCalculator.Ctx ctx, String code, Set<String> codes, Map<String, Integer> memo, int depth) {
        Integer known = memo.get(code);
        if (known != null) return known;
        if (depth > BomCalculator.MAX_DEPTH) throw new ValidationError("Riferimento circolare intorno a " + code);
        int level = 0;
        for (String parent : codes) {
            Optional<Bom> b = ctx.releasedBom(parent);
            if (b.isEmpty()) continue;
            for (BomResolver.Active a : ctx.resolver.active(b.get())) {
                if (a.row().itemCode().equals(code)) {
                    level = Math.max(level, planLevel(ctx, parent, codes, memo, depth + 1) + 1);
                }
            }
        }
        memo.put(code, level);
        return level;
    }

    /** Livelli per la vista ad albero dei gruppi: utile al filtro per ramo. */
    public static Map<String, Integer> counts(List<PlanLine> lines) {
        Map<String, Integer> m = new TreeMap<>();
        for (PlanLine l : lines) m.merge(l.action(), 1, Integer::sum);
        return m;
    }
}
