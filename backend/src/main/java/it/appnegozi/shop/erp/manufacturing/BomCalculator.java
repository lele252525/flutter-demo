package it.appnegozi.shop.erp.manufacturing;

import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Calcoli sulla distinta, a tutti i livelli (dall'MVP "SGA"): esplosione con costi e tempi,
 * analisi dei costi (anche per categoria), dei tempi, prelievi per la produzione,
 * lavorazioni proprie, fabbisogni, riepilogo esploso, questionario del configuratore.
 * <p>
 * Ogni sottolivello usa la distinta rilasciata del componente; senza distinta il
 * componente è un materiale acquistato, al costo di riferimento delle impostazioni.
 */
@Service
public class BomCalculator {

    static final int MAX_DEPTH = 25;

    public static final String MAKE = "PRODURRE";
    public static final String BUY = "ACQUISTARE";
    public static final String PHANTOM = "FANTASMA";
    public static final String PLANNING = "PIANIFICAZIONE";

    private final BomRepository boms;
    private final ItemFacts itemFacts;
    private final WorkstationService workstations;

    public BomCalculator(BomRepository boms, ItemFacts itemFacts, WorkstationService workstations) {
        this.boms = boms;
        this.itemFacts = itemFacts;
        this.workstations = workstations;
    }

    // =====================================================================
    // risultati
    // =====================================================================

    /** Nodo dell'esplosione. Costo unitario = componenti + fasi proprie / quantità. */
    public record Node(String itemCode, String itemName, String stockUom, int level, String bom, UUID bomRow,
                       double perParent, double totalQty, double unitCost, double totalCost, double ownLabourCost,
                       double ownMinutes, int leadTimeDays, int startDay, boolean phantom, boolean planning,
                       boolean conditioned, String category, List<Node> children) {
    }

    /** Riga di lavorazione: una fase di un livello per la quantità che serve. */
    public record LabourLine(int level, String itemCode, String itemName, int idx, String description,
                             String workstation, String workstationName, String department, boolean external,
                             double qty, double setupMinutes, double runMinutes, double totalMinutes, double hourRate,
                             double pieceRate, double cost) {
    }

    /** Materiale acquistato (foglia dell'esplosione), con la sua categoria. */
    public record Material(String itemCode, String itemName, String stockUom, double qty, double unitCost, double cost,
                           String category, String categoryPath, String macroCategory) {
    }

    public record DepartmentTime(String department, double setupMinutes, double runMinutes, double totalMinutes) {
    }

    /** Costo per categoria: macro con il dettaglio delle categorie assegnate. */
    public record CategoryCost(String code, String description, int materials, double cost, double percent,
                               List<CategoryCost> details) {
    }

    public record Explosion(Node root, double quantity, double materialCost, double internalLabour,
                            double externalLabour, double labourCost, double totalCost, double unitCost,
                            int cumulativeLeadTime, double setupMinutes, double runMinutes, String configuration,
                            List<Material> materials, List<LabourLine> labour, List<DepartmentTime> departments) {
    }

    public record CostAnalysis(double quantity, double materialCost, double internalLabour, double externalLabour,
                               double labourCost, double totalCost, double unitCost, List<Material> materials,
                               List<LabourLine> labour, List<CategoryCost> byCategory) {
    }

    public record TimeAnalysis(double quantity, double setupMinutes, double runMinutes, double totalMinutes,
                               double minutesPerPiece, List<DepartmentTime> departments, List<LabourLine> labour) {
    }

    /** Prelievo per la produzione: riga della distinta (anche di un fantasma) e quantità. */
    public record Issue(int idx, UUID bomRow, String itemCode, String itemName, String stockUom, double qty) {
    }

    public record Issues(List<Issue> issues, String configuration) {
    }

    public record Requirement(String itemCode, String itemName, String stockUom, double required, double stock,
                              double reserved, double shortage, String category) {
    }

    public record Requirements(double quantity, String warehouse, List<Requirement> components,
                               List<Requirement> rawMaterials, boolean producible) {
    }

    public record SummaryLine(String itemCode, String itemName, String stockUom, double qty, int level, int startDay,
                              String action, String category) {
    }

    public record ExplodedSummary(double quantity, List<SummaryLine> lines, List<Integer> profile, int depth,
                                  String structure, int cumulativeLeadTime) {
    }

    /** Questionario del configuratore. */
    public record Option(UUID row, String itemCode, String itemName, boolean isDefault, String bomItem) {
    }

    public record OptionGroup(String group, String bomItem, List<Option> options) {
    }

    public record ParameterQuestion(String code, String description, String uom, Double minValue, Double maxValue,
                                    Double defaultValue) {
    }

    public record Questionnaire(List<OptionGroup> groups, List<Option> optional, List<ParameterQuestion> parameters,
                                List<Bom.Constraint> constraints) {
    }

    public record Configured(String configuration, String encoded, Explosion explosion) {
    }

    // =====================================================================
    // contesto di un calcolo
    // =====================================================================

    /** Distinte e dati degli articoli letti una volta per calcolo. */
    final class Ctx {
        final ItemFacts.Session facts = itemFacts.session();
        final BomResolver resolver;
        private final Map<String, Optional<Bom>> released = new HashMap<>();
        private final Map<String, WorkstationService.Workstation> stations = new HashMap<>();

        Ctx(Configuration config) {
            this.resolver = new BomResolver(config);
        }

        Optional<Bom> releasedBom(String item) {
            return released.computeIfAbsent(item, i -> boms.releasedOf(i).flatMap(boms::find));
        }

        WorkstationService.Workstation station(String name) {
            return stations.computeIfAbsent(name, workstations::get);
        }
    }

    Ctx context(Configuration config) {
        return new Ctx(config);
    }

    /** Accumulatori dell'esplosione. */
    private static final class Acc {
        final Map<String, double[]> materials = new TreeMap<>();   // codice -> [quantità, costo unitario]
        final List<LabourLine> labour = new ArrayList<>();
        final Map<String, double[]> departments = new LinkedHashMap<>();
        double internal;
        double external;
        double setup;
        double run;
        int maxStart;
    }

    // =====================================================================
    // esplosione
    // =====================================================================

    public Explosion explode(Bom bom, double quantity, Configuration config) {
        Ctx ctx = context(config);
        return explode(ctx, bom, quantity);
    }

    Explosion explode(Ctx ctx, Bom bom, double quantity) {
        if (quantity <= 0) {
            throw new ValidationError("La quantità deve essere maggiore di zero");
        }
        Acc acc = new Acc();
        ItemFacts.Fact root = ctx.facts.fact(bom.item());
        int start = root.leadTimeDays();
        acc.maxStart = start;
        Node node = node(ctx, acc, bom.item(), bom, null, 0, 1, quantity, start, false);

        List<Material> materials = new ArrayList<>();
        double materialCost = 0;
        for (var e : acc.materials.entrySet()) {
            ItemFacts.Fact f = ctx.facts.fact(e.getKey());
            ItemFacts.Category c = ctx.facts.category(e.getKey());
            double cost = Calc.money(e.getValue()[0] * e.getValue()[1]);
            materials.add(new Material(f.code(), f.name(), f.stockUom(), Calc.qty(e.getValue()[0]), e.getValue()[1],
                    cost, c.group(), c.path(), c.macro()));
            materialCost += e.getValue()[0] * e.getValue()[1];
        }
        List<DepartmentTime> departments = acc.departments.entrySet().stream()
                .map(e -> new DepartmentTime(e.getKey(), Calc.money(e.getValue()[0]), Calc.money(e.getValue()[1]),
                        Calc.money(e.getValue()[0] + e.getValue()[1])))
                .sorted(Comparator.comparingDouble(DepartmentTime::totalMinutes).reversed())
                .toList();
        double labourCost = acc.internal + acc.external;
        return new Explosion(node, quantity, Calc.money(materialCost), Calc.money(acc.internal),
                Calc.money(acc.external), Calc.money(labourCost), Calc.money(materialCost + labourCost),
                Calc.qty(node.unitCost()), acc.maxStart, Calc.money(acc.setup), Calc.money(acc.run),
                ctx.resolver.description(), materials, acc.labour, departments);
    }

    private Node node(Ctx ctx, Acc acc, String itemCode, Bom bom, UUID bomRow, int level, double perParent,
                      double total, int start, boolean conditioned) {
        if (level > MAX_DEPTH) {
            throw new ValidationError("Riferimento circolare: la distinta di " + itemCode + " ha più di "
                    + MAX_DEPTH + " livelli");
        }
        ItemFacts.Fact fact = ctx.facts.fact(itemCode);
        ItemFacts.Category category = ctx.facts.category(itemCode);
        acc.maxStart = Math.max(acc.maxStart, start);
        if (bom == null) {
            double cost = ctx.facts.cost(itemCode);
            acc.materials.merge(itemCode, new double[]{total, cost}, (a, b) -> new double[]{a[0] + b[0], a[1]});
            return new Node(itemCode, fact.name(), fact.stockUom(), level, null, bomRow, perParent, Calc.qty(total),
                    cost, Calc.money(cost * total), 0, 0, fact.leadTimeDays(), start, false, fact.planning(),
                    conditioned, category.path(), List.of());
        }

        List<Node> children = new ArrayList<>();
        double childrenCost = 0;
        for (BomResolver.Active a : ctx.resolver.active(bom)) {
            double q = a.effectiveQty();
            String child = a.row().itemCode();
            Bom childBom = ctx.releasedBom(child).orElse(null);
            int childStart = start + ctx.facts.fact(child).leadTimeDays();
            Node n = node(ctx, acc, child, childBom, a.row().name(), level + 1, q, q * total, childStart,
                    conditioned || a.row().conditioned());
            children.add(n);
            childrenCost += n.unitCost() * q;
        }

        double ownCost = 0;
        double ownMinutes = 0;
        for (Bom.Operation op : bom.operations()) {
            WorkstationService.Workstation ws = ctx.station(op.workstation());
            double run = op.timePerUnit() * total;
            double minutes = op.setupTime() + run;
            double cost = ws.cost(total, minutes);
            ownCost += cost;
            ownMinutes += minutes;
            if (ws.isExternal()) acc.external += cost;
            else acc.internal += cost;
            acc.setup += op.setupTime();
            acc.run += run;
            String dep = ws.department() == null ? ws.workstationName() : ws.department();
            acc.departments.merge(dep, new double[]{op.setupTime(), run}, (x, y) -> new double[]{x[0] + y[0], x[1] + y[1]});
            acc.labour.add(new LabourLine(level, itemCode, fact.name(), op.idx(),
                    op.description() == null ? ws.workstationName() : op.description(), ws.name(),
                    ws.workstationName(), dep, ws.isExternal(), Calc.qty(total), Calc.money(op.setupTime()),
                    Calc.money(run), Calc.money(minutes), ws.hourRate(), ws.pieceRate(), Calc.money(cost)));
        }
        double unitCost = Calc.round(childrenCost + ownCost / total, 10);
        boolean phantom = level > 0 && !fact.stockItem() && !fact.planning();
        return new Node(itemCode, fact.name(), fact.stockUom(), level, bom.name(), bomRow, perParent, Calc.qty(total),
                unitCost, Calc.money(unitCost * total), Calc.money(ownCost), Calc.money(ownMinutes),
                fact.leadTimeDays(), start, phantom, fact.planning(), conditioned, category.path(), children);
    }

    // =====================================================================
    // costi, tempi, costo standard
    // =====================================================================

    public CostAnalysis costs(Bom bom, double quantity, Configuration config) {
        Explosion x = explode(bom, quantity, config);
        return new CostAnalysis(quantity, x.materialCost(), x.internalLabour(), x.externalLabour(), x.labourCost(),
                x.totalCost(), x.unitCost(), x.materials(), x.labour(), byCategory(x.materials()));
    }

    /**
     * Costo dei materiali per macrocategoria e, dentro, per categoria assegnata. Le macro in
     * ordine di costo, "Senza categoria" sempre in fondo.
     */
    static List<CategoryCost> byCategory(List<Material> materials) {
        double total = materials.stream().mapToDouble(Material::cost).sum();
        Map<String, List<Material>> byMacro = new LinkedHashMap<>();
        for (Material m : materials) {
            byMacro.computeIfAbsent(m.macroCategory(), k -> new ArrayList<>()).add(m);
        }
        List<CategoryCost> macros = new ArrayList<>();
        CategoryCost none = null;
        for (var e : byMacro.entrySet()) {
            List<Material> list = e.getValue();
            double cost = Calc.money(list.stream().mapToDouble(Material::cost).sum());
            if (e.getKey() == null) {
                none = new CategoryCost(null, "Senza categoria", list.size(), cost, percent(cost, total), List.of());
                continue;
            }
            Map<String, List<Material>> byGroup = new LinkedHashMap<>();
            for (Material m : list) byGroup.computeIfAbsent(m.category(), k -> new ArrayList<>()).add(m);
            List<CategoryCost> details = byGroup.entrySet().stream()
                    .map(g -> {
                        double c = Calc.money(g.getValue().stream().mapToDouble(Material::cost).sum());
                        return new CategoryCost(g.getKey(), g.getValue().getFirst().categoryPath(), g.getValue().size(),
                                c, percent(c, total), List.of());
                    })
                    .sorted(Comparator.comparingDouble(CategoryCost::cost).reversed())
                    .toList();
            macros.add(new CategoryCost(e.getKey(), e.getKey(), list.size(), cost, percent(cost, total), details));
        }
        macros.sort(Comparator.comparingDouble(CategoryCost::cost).reversed());
        if (none != null) macros.add(none);
        return macros;
    }

    private static double percent(double cost, double total) {
        return total == 0 ? 0 : Calc.money(cost * 100 / total);
    }

    public TimeAnalysis times(Bom bom, double quantity, Configuration config) {
        Explosion x = explode(bom, quantity, config);
        double total = x.setupMinutes() + x.runMinutes();
        return new TimeAnalysis(quantity, x.setupMinutes(), x.runMinutes(), Calc.money(total),
                Calc.money(total / quantity), x.departments(), x.labour());
    }

    /** Costo standard: unitario sul lotto standard, configurazione predefinita. */
    public double standardCost(Bom bom, Configuration config) {
        return explode(bom, bom.quantity(), config).unitCost();
    }

    /** Per la scheda: sul lotto standard; se la configurazione predefinita non regge, con tutte le righe. */
    public Explosion standard(Bom bom) {
        try {
            return explode(bom, bom.quantity(), Configuration.production());
        } catch (ValidationError e) {
            return explode(bom, bom.quantity(), Configuration.all(Bom.VIEW_PRODUCTION));
        }
    }

    // =====================================================================
    // produzione: prelievi e lavorazioni proprie
    // =====================================================================

    /** Configurazione per la produzione: sempre la vista di produzione, con le scelte date. */
    static Configuration forProduction(Configuration c) {
        return c == null ? Configuration.production()
                : new Configuration(Bom.VIEW_PRODUCTION, c.chosen(), c.excluded(), c.parameters(), false);
    }

    /**
     * Cosa si preleva per produrre {@code quantity}: i componenti di magazzino; quelli non di
     * magazzino con una distinta rilasciata si attraversano (fantasmi); gli altri si saltano.
     */
    public Issues issues(Bom bom, double quantity, Configuration config) {
        if (quantity <= 0) {
            throw new ValidationError("La quantità deve essere maggiore di zero");
        }
        Ctx ctx = context(forProduction(config));
        Map<UUID, Issue> out = new LinkedHashMap<>();
        collectIssues(ctx, bom, quantity, null, out, 0);
        ctx.resolver.verifyChoices();
        return new Issues(new ArrayList<>(out.values()), ctx.resolver.description());
    }

    private void collectIssues(Ctx ctx, Bom bom, double parentQty, Integer phantomIdx, Map<UUID, Issue> out, int depth) {
        if (depth > MAX_DEPTH) {
            throw new ValidationError("Riferimento circolare nella distinta di " + bom.item());
        }
        for (BomResolver.Active a : ctx.resolver.active(bom)) {
            double q = Calc.qty(a.effectiveQty() * parentQty);
            String code = a.row().itemCode();
            ItemFacts.Fact f = ctx.facts.fact(code);
            int idx = phantomIdx == null ? a.row().idx() : phantomIdx;
            if (f.stockItem()) {
                out.merge(a.row().name(), new Issue(idx, a.row().name(), code, f.name(), f.stockUom(), q),
                        (x, y) -> new Issue(x.idx(), x.bomRow(), x.itemCode(), x.itemName(), x.stockUom(),
                                Calc.qty(x.qty() + y.qty())));
            } else {
                Optional<Bom> child = ctx.releasedBom(code);
                if (child.isPresent()) collectIssues(ctx, child.get(), q, idx, out, depth + 1);
            }
        }
    }

    /** Lavorazioni di questa distinta per {@code quantity} più quelle dei fantasmi (non dei semilavorati a magazzino). */
    public double ownLabourCost(Bom bom, double quantity, Configuration config) {
        Ctx ctx = context(forProduction(config));
        return Calc.money(ownLabour(ctx, bom, quantity, 0));
    }

    private double ownLabour(Ctx ctx, Bom bom, double quantity, int depth) {
        if (depth > MAX_DEPTH) {
            throw new ValidationError("Riferimento circolare nella distinta di " + bom.item());
        }
        double cost = 0;
        for (Bom.Operation op : bom.operations()) {
            WorkstationService.Workstation ws = ctx.station(op.workstation());
            cost += ws.cost(quantity, op.setupTime() + op.timePerUnit() * quantity);
        }
        for (BomResolver.Active a : ctx.resolver.active(bom)) {
            ItemFacts.Fact f = ctx.facts.fact(a.row().itemCode());
            if (f.stockItem()) continue;
            Optional<Bom> child = ctx.releasedBom(f.code());
            if (child.isPresent()) {
                cost += ownLabour(ctx, child.get(), Calc.qty(a.effectiveQty() * quantity), depth + 1);
            }
        }
        return cost;
    }

    // =====================================================================
    // fabbisogni
    // =====================================================================

    /**
     * Componenti diretti (quello che preleverebbe la produzione) e materie prime (foglie
     * dell'esplosione), con giacenza, impegnato (solo mostrato) e mancante.
     */
    public Requirements requirements(Bom bom, double quantity, String warehouse, Configuration config) {
        Configuration production = forProduction(config);
        Issues issues = issues(bom, quantity, production);
        Ctx ctx = context(production);
        Map<String, Double> direct = new LinkedHashMap<>();
        for (Issue i : issues.issues()) direct.merge(i.itemCode(), i.qty(), Double::sum);
        List<Requirement> components = direct.entrySet().stream()
                .map(e -> requirement(ctx, e.getKey(), e.getValue(), warehouse)).toList();

        Explosion x = explode(ctx, bom, quantity);
        List<Requirement> raw = x.materials().stream()
                .filter(m -> ctx.facts.fact(m.itemCode()).stockItem())
                .map(m -> requirement(ctx, m.itemCode(), m.qty(), warehouse)).toList();
        boolean producible = components.stream().allMatch(r -> r.shortage() == 0);
        return new Requirements(quantity, warehouse, components, raw, producible);
    }

    private static Requirement requirement(Ctx ctx, String code, double required, String warehouse) {
        ItemFacts.Fact f = ctx.facts.fact(code);
        double req = Calc.qty(required);
        double stock = ctx.facts.stock(code, warehouse);
        double reserved = ctx.facts.reserved(code, warehouse);
        double shortage = Calc.qty(Math.max(0, req - Math.max(stock, 0)));
        return new Requirement(code, f.name(), f.stockUom(), req, Calc.qty(stock), Calc.qty(reserved), shortage,
                ctx.facts.category(code).path());
    }

    // =====================================================================
    // riepilogo esploso
    // =====================================================================

    public ExplodedSummary summary(Bom bom, double quantity, Configuration config) {
        Ctx ctx = context(config);
        Explosion x = explode(ctx, bom, quantity);
        Map<String, double[]> totals = new LinkedHashMap<>();   // [quantità, livello, inizio]
        Map<String, Node> first = new LinkedHashMap<>();
        Map<Integer, Integer> profile = new TreeMap<>();
        Deque<Node> queue = new ArrayDeque<>(x.root().children());
        int depth = 0;
        while (!queue.isEmpty()) {
            Node n = queue.poll();
            depth = Math.max(depth, n.level());
            profile.merge(n.level(), 1, Integer::sum);
            totals.merge(n.itemCode(), new double[]{n.totalQty(), n.level(), n.startDay()},
                    (a, b) -> new double[]{a[0] + b[0], Math.max(a[1], b[1]), Math.max(a[2], b[2])});
            first.putIfAbsent(n.itemCode(), n);
            queue.addAll(n.children());
        }
        List<SummaryLine> lines = new ArrayList<>();
        for (var e : totals.entrySet()) {
            Node n = first.get(e.getKey());
            lines.add(new SummaryLine(n.itemCode(), n.itemName(), n.stockUom(), Calc.qty(e.getValue()[0]),
                    (int) e.getValue()[1], (int) e.getValue()[2], action(n), n.category()));
        }
        List<Integer> counts = new ArrayList<>();
        for (int l = 1; l <= depth; l++) counts.add(profile.getOrDefault(l, 0));
        return new ExplodedSummary(quantity, lines, counts, depth, depth <= 1 ? "A_PETTINE" : "COMPLESSA",
                x.cumulativeLeadTime());
    }

    static String action(Node n) {
        if (n.planning()) return PLANNING;
        if (n.phantom()) return PHANTOM;
        if (n.children().isEmpty()) return BUY;
        return MAKE;
    }

    // =====================================================================
    // configuratore
    // =====================================================================

    /** Le domande: alternative, accessori, parametri usati e vincoli, a tutti i livelli (vista di produzione). */
    public Questionnaire questionnaire(Bom bom) {
        Ctx ctx = context(Configuration.production());
        Map<String, OptionGroup> groups = new LinkedHashMap<>();
        List<Option> optional = new ArrayList<>();
        Map<String, ParameterQuestion> params = new LinkedHashMap<>();
        List<Bom.Constraint> constraints = new ArrayList<>();
        walkOptions(ctx, bom, groups, optional, params, constraints, new ArrayList<>());
        return new Questionnaire(new ArrayList<>(groups.values()), optional, new ArrayList<>(params.values()),
                constraints);
    }

    private void walkOptions(Ctx ctx, Bom bom, Map<String, OptionGroup> groups, List<Option> optional,
                             Map<String, ParameterQuestion> params, List<Bom.Constraint> constraints, List<String> path) {
        if (path.contains(bom.name()) || path.size() > MAX_DEPTH) return;
        path.add(bom.name());
        for (Bom.Row r : bom.items()) {
            if (!BomResolver.inView(r, Bom.VIEW_PRODUCTION)) continue;
            Option o = new Option(r.name(), r.itemCode(), r.itemName(), r.isDefault(), bom.item());
            if (r.variantGroup() != null) {
                String key = bom.item() + "|" + r.variantGroup();
                groups.computeIfAbsent(key, k -> new OptionGroup(r.variantGroup(), bom.item(), new ArrayList<>()))
                        .options().add(o);
            } else if (r.isOptional()) {
                optional.add(o);
            }
            if (r.parameter() != null && !params.containsKey(r.parameter())) {
                bom.parameters().stream().filter(p -> p.code().equals(r.parameter())).findFirst()
                        .ifPresent(p -> params.put(p.code(), new ParameterQuestion(p.code(), p.description(), p.uom(),
                                p.minValue(), p.maxValue(), p.defaultValue())));
            }
        }
        constraints.addAll(bom.constraints());
        for (Bom.Row r : bom.items()) {
            if (!BomResolver.inView(r, Bom.VIEW_PRODUCTION)) continue;
            ctx.releasedBom(r.itemCode()).ifPresent(child ->
                    walkOptions(ctx, child, groups, optional, params, constraints, path));
        }
        path.removeLast();
    }

    /** Calcolo con le scelte: descrizione, struttura e costi. */
    public Configured configure(Bom bom, double quantity, Configuration config) {
        Ctx ctx = context(forProduction(config));
        Explosion x = explode(ctx, bom, quantity);
        ctx.resolver.verifyChoices();
        return new Configured(x.configuration(), forProduction(config).encode(), x);
    }

    /** Il nodo che contiene una riga (per le viste ad albero). */
    static Optional<Node> find(Node root, UUID row) {
        if (Objects.equals(root.bomRow(), row)) return Optional.of(root);
        for (Node c : root.children()) {
            Optional<Node> f = find(c, row);
            if (f.isPresent()) return f;
        }
        return Optional.empty();
    }
}
