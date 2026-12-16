/*
 * Ispirato a ERPNext (erpnext/manufacturing/doctype/bom/bom.py: validate_materials,
 * check_recursion, validate_uom_is_interger). Copyright (c) Frappe Technologies Pvt. Ltd.
 * and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: versioni bozza/rilasciata/obsoleta, viste, alternative, accessori, parametri
 * e vincoli con le regole dell'MVP "SGA".
 */
package it.appnegozi.shop.erp.manufacturing;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Distinte base: bozze, rilascio, versioni. */
@Service
public class BomService {

    private static final Pattern PARAMETER_CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    private final BomRepository boms;
    private final BomStructure structure;
    private final BomCalculator calculator;
    private final ItemFacts itemFacts;
    private final ItemRepository items;
    private final WorkstationService workstations;

    public BomService(BomRepository boms, BomStructure structure, BomCalculator calculator, ItemFacts itemFacts,
                      ItemRepository items, WorkstationService workstations) {
        this.boms = boms;
        this.structure = structure;
        this.calculator = calculator;
        this.itemFacts = itemFacts;
        this.items = items;
        this.workstations = workstations;
    }

    public Bom get(String name) {
        return boms.find(name).orElseThrow(() -> new DocumentNotFound("BOM", name));
    }

    /** Elenco con la categoria (percorso nei gruppi) di ogni articolo. */
    public List<Bom.Summary> list(String status, String itemGroup, boolean withoutGroup, String text) {
        ItemFacts.Session facts = itemFacts.session();
        return boms.list(status, blankToNull(itemGroup), withoutGroup, text).stream()
                .map(s -> {
                    ItemFacts.Category c = facts.category(s.item());
                    return new Bom.Summary(s.name(), s.item(), s.itemName(), s.itemGroup(), c.path(), c.macro(),
                            s.version(), s.description(), s.status(), s.quantity(), s.components(), s.operations(),
                            s.planning(), s.configurable());
                })
                .toList();
    }

    /** Tutte le versioni di un articolo, dalla più recente. */
    public List<Bom.Summary> versionsOf(String item) {
        return boms.list(null, null, false, item).stream().filter(s -> s.item().equals(item))
                .sorted(java.util.Comparator.comparingInt(Bom.Summary::version).reversed()).toList();
    }

    // =====================================================================
    // creazione e modifica della bozza
    // =====================================================================

    @Transactional
    public Bom create(Bom.Form form, String owner) {
        String item = blankToNull(form.item());
        if (item == null) {
            throw new ValidationError("Indica l'articolo della distinta");
        }
        ItemFacts.Fact parent = itemFacts.session().fact(item);
        if (parent.template()) {
            throw new ValidationError(item + " è un modello: la distinta si fa sulle varianti");
        }
        int version = boms.nextVersion(item);
        String name = "BOM-" + item + "-" + String.format("%03d", version);
        boms.insertHeader(new Bom(name, item, null, null, version, blankToNull(form.description()),
                blankToNull(form.remarks()), quantity(form.quantity()), Bom.DRAFT, null, null, owner, List.of(),
                List.of(), List.of(), List.of()));
        applyContent(get(name), form, true);
        return get(name);
    }

    @Transactional
    public Bom update(String name, Bom.Form form) {
        Bom bom = get(name);
        requireDraft(bom);
        if (form.item() != null && !form.item().isBlank() && !form.item().strip().equals(bom.item())) {
            throw new ValidationError("L'articolo di una distinta non cambia: creane una nuova");
        }
        boms.updateHeader(name, blankToNull(form.description()), blankToNull(form.remarks()), quantity(form.quantity()));
        applyContent(get(name), form, false);
        return get(name);
    }

    private static double quantity(Double q) {
        double value = q == null ? 1 : q;
        if (value <= 0) {
            throw new ValidationError("Il lotto standard deve essere maggiore di zero");
        }
        return value;
    }

    /** Righe sempre sostituite; fasi, parametri e vincoli solo se arrivano. */
    private void applyContent(Bom bom, Bom.Form form, boolean isNew) {
        ItemFacts.Session facts = itemFacts.session();
        ItemFacts.Fact parent = facts.fact(bom.item());

        // ---- parametri (servono alle righe) ----
        List<Bom.Parameter> params = form.parameters() == null ? bom.parameters() : parameters(form.parameters());
        Set<String> paramCodes = new HashSet<>();
        params.forEach(p -> paramCodes.add(p.code()));

        // ---- righe ----
        List<Bom.RowForm> rowForms = form.items() == null ? List.of() : form.items().stream()
                .filter(r -> r != null && blankToNull(r.itemCode()) != null).toList();
        if (rowForms.isEmpty()) {
            throw new ValidationError("Aggiungi almeno un componente");
        }
        List<Bom.Row> rows = new ArrayList<>();
        int auto = 0;
        for (Bom.RowForm f : rowForms) {
            auto += 10;
            rows.add(row(bom, parent, f, f.idx() != null && f.idx() > 0 ? f.idx() : auto, paramCodes, facts));
        }
        validateRows(rows);

        // ---- fasi ----
        List<Bom.Operation> ops = form.operations() == null ? bom.operations() : operations(bom, form.operations());
        if (parent.planning() && !ops.isEmpty()) {
            throw new ValidationError(bom.item() + " è un codice fittizio: non si lavora, niente fasi");
        }

        // ---- vincoli ----
        Set<String> conditionedItems = new HashSet<>();
        rows.stream().filter(Bom.Row::conditioned).forEach(r -> conditionedItems.add(r.itemCode()));
        List<Bom.Constraint> constraints;
        if (form.constraints() == null) {
            // restano quelli ancora validi
            constraints = bom.constraints().stream()
                    .filter(c -> conditionedItems.contains(c.ifItem()) && conditionedItems.contains(c.thenItem()))
                    .toList();
        } else {
            constraints = constraints(form.constraints(), conditionedItems);
        }
        // i parametri usati devono esistere (anche dopo una modifica dei soli parametri)
        boms.replaceParameters(bom.name(), params);
        boms.replaceRows(bom.name(), rows);
        boms.replaceOperations(bom.name(), ops);
        boms.replaceConstraints(bom.name(), constraints);
    }

    private Bom.Row row(Bom bom, ItemFacts.Fact parent, Bom.RowForm f, int idx, Set<String> paramCodes,
                        ItemFacts.Session facts) {
        String code = f.itemCode().strip();
        String where = "Componente " + code + ": ";
        ItemFacts.Fact c = facts.fact(code);
        if (c.template()) {
            throw new ValidationError(where + "è un modello, scegli una variante");
        }
        if (!c.stockItem() && !c.planning() && !boms.hasAnyBom(code)) {
            throw new ValidationError(where + "non si tiene a magazzino e non ha una distinta: è un servizio");
        }
        structure.checkCycle(bom.item(), code);
        double qty = f.qty() == null ? 0 : f.qty();
        if (qty <= 0) {
            throw new ValidationError(where + "la quantità deve essere maggiore di zero");
        }
        double scrap = f.scrapPct() == null ? 0 : f.scrapPct();
        if (scrap < 0 || scrap >= 100) {
            throw new ValidationError(where + "lo scarto va da 0 a 99,99%");
        }
        String uom = blankToNull(f.uom());
        double factor = 1;
        if (uom != null && uom.equals(c.stockUom())) uom = null;
        if (uom != null) {
            String u = uom;
            factor = items.conversionFactor(code, u).orElseThrow(() -> new ValidationError(where + "l'unità " + u
                    + " non è tra le confezioni dell'articolo (unità di magazzino: " + c.stockUom() + ")"));
        }
        String view = blankToNull(f.bomView()) == null ? Bom.VIEW_ALL : f.bomView().strip();
        if (!Bom.VIEWS.contains(view)) {
            throw new ValidationError(where + "vista non valida: " + view);
        }
        String group = blankToNull(f.variantGroup()) == null ? null : f.variantGroup().strip().toUpperCase();
        boolean optional = Boolean.TRUE.equals(f.isOptional());
        if (group != null && optional) {
            throw new ValidationError(where + "o è un'alternativa di un gruppo o un accessorio facoltativo, non entrambe");
        }
        boolean isDefault = Boolean.TRUE.equals(f.isDefault()) && (group != null || optional);
        String parameter = blankToNull(f.parameter()) == null ? null : f.parameter().strip().toUpperCase();
        if (parameter != null && !paramCodes.contains(parameter)) {
            throw new ValidationError(where + "il parametro " + parameter + " non è tra quelli della distinta");
        }
        return new Bom.Row(null, idx, code, c.name(), c.stockUom(), qty, uom, factor, scrap, view, group, optional,
                isDefault, parameter, blankToNull(f.remarks()));
    }

    private static void validateRows(List<Bom.Row> rows) {
        for (int i = 0; i < rows.size(); i++) {
            for (int j = i + 1; j < rows.size(); j++) {
                Bom.Row a = rows.get(i);
                Bom.Row b = rows.get(j);
                if (a.itemCode().equals(b.itemCode()) && !a.conditioned() && !b.conditioned()
                        && Bom.viewsOverlap(a.bomView(), b.bomView())) {
                    throw new ValidationError("Il componente " + a.itemCode() + " è presente più volte nella stessa vista");
                }
            }
        }
        Map<String, Integer> defaults = new HashMap<>();
        for (Bom.Row r : rows) {
            if (r.variantGroup() != null && r.isDefault() && defaults.merge(r.variantGroup(), 1, Integer::sum) > 1) {
                throw new ValidationError("Nel gruppo " + r.variantGroup() + " c'è più di una scelta predefinita");
            }
        }
    }

    private List<Bom.Operation> operations(Bom bom, List<Bom.OperationForm> forms) {
        Set<String> current = new HashSet<>();
        bom.operations().forEach(o -> current.add(o.workstation()));
        List<Bom.Operation> out = new ArrayList<>();
        int idx = 0;
        for (Bom.OperationForm f : forms) {
            if (f == null || blankToNull(f.workstation()) == null) continue;
            String code = f.workstation().strip().toUpperCase();
            WorkstationService.Workstation ws = workstations.find(code)
                    .orElseThrow(() -> new ValidationError("Il centro di lavoro " + code + " non esiste"));
            if (ws.disabled() && !current.contains(code)) {
                throw new ValidationError("Il centro di lavoro " + code + " è disattivato");
            }
            double setup = f.setupTime() == null ? 0 : f.setupTime();
            double run = f.timePerUnit() == null ? 0 : f.timePerUnit();
            if (setup < 0 || run < 0) {
                throw new ValidationError("Fase " + code + ": i tempi non possono essere negativi");
            }
            idx += 10;
            out.add(new Bom.Operation(null, idx, code, ws.workstationName(), blankToNull(f.description()), setup, run,
                    blankToNull(f.tools()), blankToNull(f.remarks())));
        }
        return out;
    }

    private static List<Bom.Parameter> parameters(List<Bom.Parameter> forms) {
        Map<String, Bom.Parameter> out = new LinkedHashMap<>();
        for (Bom.Parameter p : forms) {
            if (p == null || blankToNull(p.code()) == null) continue;
            String code = p.code().strip().toUpperCase();
            if (!PARAMETER_CODE.matcher(code).matches()) {
                throw new ValidationError("Codice del parametro non valido: " + code + " (lettere, numeri e _ , inizia con una lettera)");
            }
            if (out.containsKey(code)) {
                throw new ValidationError("Il parametro " + code + " compare più volte");
            }
            if (p.minValue() != null && p.maxValue() != null && p.minValue() > p.maxValue()) {
                throw new ValidationError("Parametro " + code + ": il minimo supera il massimo");
            }
            Double def = p.defaultValue();
            if (def != null && ((p.minValue() != null && def < p.minValue()) || (p.maxValue() != null && def > p.maxValue()))) {
                throw new ValidationError("Parametro " + code + ": il valore predefinito è fuori dall'intervallo");
            }
            out.put(code, new Bom.Parameter(code, blankToNull(p.description()), blankToNull(p.uom()), p.minValue(),
                    p.maxValue(), def));
        }
        return new ArrayList<>(out.values());
    }

    private static List<Bom.Constraint> constraints(List<Bom.Constraint> forms, Set<String> conditionedItems) {
        List<Bom.Constraint> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Bom.Constraint c : forms) {
            if (c == null || blankToNull(c.ifItem()) == null || blankToNull(c.thenItem()) == null) continue;
            String type = blankToNull(c.constraintType()) == null ? Bom.REQUIRES : c.constraintType().strip();
            if (!Bom.REQUIRES.equals(type) && !Bom.EXCLUDES.equals(type)) {
                throw new ValidationError("Tipo di vincolo non valido: " + type);
            }
            String a = c.ifItem().strip();
            String b = c.thenItem().strip();
            if (a.equals(b)) {
                throw new ValidationError("Un vincolo collega due componenti diversi");
            }
            if (!conditionedItems.contains(a) || !conditionedItems.contains(b)) {
                throw new ValidationError("I vincoli collegano solo alternative di varianti o accessori facoltativi");
            }
            if (!seen.add(type + a + b)) {
                throw new ValidationError("Il vincolo " + a + " → " + b + " è ripetuto");
            }
            out.add(new Bom.Constraint(type, a, b, blankToNull(c.remarks())));
        }
        return out;
    }

    // =====================================================================
    // stato
    // =====================================================================

    /**
     * Rilascio: la versione diventa quella in uso, la precedente obsoleta. Servono almeno un
     * componente, nessun ciclo, i componenti non di magazzino con una distinta rilasciata e
     * una configurazione predefinita valida.
     */
    @Transactional
    public Bom release(String name, String user) {
        Bom bom = get(name);
        if (bom.released()) {
            return bom;
        }
        if (bom.items().isEmpty()) {
            throw new ValidationError("Una distinta senza componenti non si rilascia");
        }
        ItemFacts.Session facts = itemFacts.session();
        for (Bom.Row r : bom.items()) {
            structure.checkCycle(bom.item(), r.itemCode());
            ItemFacts.Fact c = facts.fact(r.itemCode());
            if (!c.stockItem() && boms.releasedOf(r.itemCode()).isEmpty()) {
                throw new ValidationError(r.itemCode() + " non si tiene a magazzino: prima rilascia la sua distinta");
            }
        }
        // la configurazione predefinita deve reggere
        calculator.explode(bom, bom.quantity(), Configuration.production());
        boms.releasedOf(bom.item()).ifPresent(old -> boms.setStatus(old, Bom.OBSOLETE, null));
        boms.setStatus(name, Bom.RELEASED, user);
        return get(name);
    }

    /** Fuori uso: l'articolo resta senza distinta in uso. */
    @Transactional
    public Bom makeObsolete(String name) {
        Bom bom = get(name);
        if (!bom.released()) {
            throw new ValidationError("Si mette fuori uso solo la versione rilasciata");
        }
        boms.setStatus(name, Bom.OBSOLETE, null);
        return get(name);
    }

    /** Copia completa in una nuova bozza (da qualsiasi stato). */
    @Transactional
    public Bom newVersion(String name, String owner) {
        Bom source = get(name);
        int version = boms.nextVersion(source.item());
        String newName = "BOM-" + source.item() + "-" + String.format("%03d", version);
        boms.insertHeader(new Bom(newName, source.item(), null, null, version, source.description(),
                source.remarks(), source.quantity(), Bom.DRAFT, null, null, owner, List.of(), List.of(), List.of(),
                List.of()));
        List<Bom.Row> rows = new ArrayList<>();
        for (Bom.Row r : source.items()) {
            double factor = r.uom() == null ? 1 : items.conversionFactor(r.itemCode(), r.uom()).orElse(r.conversionFactor());
            rows.add(new Bom.Row(UUID.randomUUID(), r.idx(), r.itemCode(), r.itemName(), r.stockUom(), r.qty(), r.uom(),
                    factor, r.scrapPct(), r.bomView(), r.variantGroup(), r.isOptional(), r.isDefault(), r.parameter(),
                    r.remarks()));
        }
        boms.replaceParameters(newName, source.parameters());
        boms.replaceRows(newName, rows);
        boms.replaceOperations(newName, source.operations());
        boms.replaceConstraints(newName, source.constraints());
        return get(newName);
    }

    @Transactional
    public void delete(String name) {
        Bom bom = get(name);
        if (!bom.draft()) {
            throw new ValidationError("La versione " + bom.version() + " non è una bozza: non si elimina, resta nello storico");
        }
        if (boms.usedByWorkOrders(name)) {
            throw new ValidationError("La distinta è usata da ordini di produzione");
        }
        boms.delete(name);
    }

    public List<BomRepository.Usage> whereUsed(String itemCode) {
        return boms.whereUsed(itemCode);
    }

    private static void requireDraft(Bom bom) {
        if (!bom.draft()) {
            throw new ValidationError("La versione " + bom.version() + " è "
                    + (bom.released() ? "rilasciata" : "obsoleta") + " e non si modifica: crea una nuova versione");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
