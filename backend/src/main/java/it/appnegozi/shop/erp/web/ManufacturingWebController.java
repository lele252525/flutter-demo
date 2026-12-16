package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.manufacturing.Bom;
import it.appnegozi.shop.erp.manufacturing.BomCalculator;
import it.appnegozi.shop.erp.manufacturing.BomService;
import it.appnegozi.shop.erp.manufacturing.BomStructure;
import it.appnegozi.shop.erp.manufacturing.Configuration;
import it.appnegozi.shop.erp.manufacturing.WorkOrder;
import it.appnegozi.shop.erp.manufacturing.WorkOrderService;
import it.appnegozi.shop.erp.manufacturing.WorkstationService;
import it.appnegozi.shop.erp.setup.SetupService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Pagine della produzione: distinte base (con analisi e configuratore), ordini di
 * produzione, piano dei fabbisogni e centri di lavoro.
 */
@Controller
@RequestMapping("/gestionale")
public class ManufacturingWebController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";
    private static final List<String> TABS = List.of("struttura", "esplosione", "riepilogo", "costi", "tempi",
            "fabbisogni", "configuratore");

    private final BomService boms;
    private final BomCalculator calculator;
    private final BomStructure structure;
    private final WorkOrderService workOrders;
    private final WorkstationService workstations;
    private final SetupService setup;
    private final Lookups lookups;

    public ManufacturingWebController(BomService boms, BomCalculator calculator, BomStructure structure,
                                      WorkOrderService workOrders, WorkstationService workstations, SetupService setup,
                                      Lookups lookups) {
        this.boms = boms;
        this.calculator = calculator;
        this.structure = structure;
        this.workOrders = workOrders;
        this.workstations = workstations;
        this.setup = setup;
        this.lookups = lookups;
    }

    // =====================================================================
    // Distinte base
    // =====================================================================

    /** {@code vista}: elenco, livelli (codici di basso livello) o uguali (distinte doppie). */
    @GetMapping("/distinte")
    public String bomList(@RequestParam(required = false) String stato, @RequestParam(required = false) String gruppo,
                          @RequestParam(required = false) String q, @RequestParam(defaultValue = "elenco") String vista,
                          Model model) {
        boolean without = "-".equals(gruppo);
        model.addAttribute("vista", vista);
        model.addAttribute("stato", stato);
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("q", q);
        model.addAttribute("groups", lookups.categoryTree());
        switch (vista) {
            case "livelli" -> model.addAttribute("levels", structure.lowLevelCodes());
            case "uguali" -> model.addAttribute("duplicates", structure.duplicates());
            default -> model.addAttribute("rows",
                    boms.list(blank(stato), without ? null : blank(gruppo), without, blank(q)));
        }
        return "gestionale/distinte/elenco";
    }

    @GetMapping("/distinte/nuova")
    public String newBom(@RequestParam(required = false) String articolo, Model model) {
        BomWebForm form = new BomWebForm();
        form.setItem(articolo);
        model.addAttribute("form", form.withBlankRows());
        return bomForm(model, null);
    }

    @PostMapping("/distinte/nuova")
    @PreAuthorize(OWNER_ONLY)
    public String createBom(@ModelAttribute("form") BomWebForm form, @RequestParam(defaultValue = "bozza") String azione,
                            Model model, RedirectAttributes flash) {
        try {
            Bom bom = boms.create(form.toForm(), user(model));
            if ("rilascia".equals(azione)) {
                boms.release(bom.name(), user(model));
                flash.addFlashAttribute("ok", "Distinta rilasciata: ora si può produrre");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata: rilasciala per usarla in produzione");
            }
            return "redirect:/gestionale/distinte/" + bom.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows();
            return bomForm(model, null);
        }
    }

    @GetMapping("/distinte/{name}/modifica")
    public String editBom(@PathVariable String name, Model model) {
        Bom bom = boms.get(name);
        model.addAttribute("form", BomWebForm.of(bom).withBlankRows());
        return bomForm(model, bom);
    }

    @PostMapping("/distinte/{name}/modifica")
    @PreAuthorize(OWNER_ONLY)
    public String updateBom(@PathVariable String name, @ModelAttribute("form") BomWebForm form,
                            @RequestParam(defaultValue = "bozza") String azione, Model model, RedirectAttributes flash) {
        Bom bom = boms.get(name);
        try {
            boms.update(name, form.toForm());
            if ("rilascia".equals(azione)) {
                boms.release(name, user(model));
                flash.addFlashAttribute("ok", "Distinta rilasciata: ora si può produrre");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/distinte/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows();
            return bomForm(model, bom);
        }
    }

    private String bomForm(Model model, Bom bom) {
        lookups.forDocuments(model);
        model.addAttribute("bom", bom);
        model.addAttribute("views", Bom.VIEWS);
        model.addAttribute("workstationOptions", workstations.list(false));
        return "gestionale/distinte/modulo";
    }

    @GetMapping("/distinte/{name}")
    public String bom(@PathVariable String name, @RequestParam(defaultValue = "struttura") String scheda,
                      @RequestParam(required = false) Double qty, @RequestParam(required = false) String magazzino,
                      @RequestParam(defaultValue = "Production") String vista,
                      @RequestParam MultiValueMap<String, String> params, Model model) {
        Bom bom = boms.get(name);
        String tab = TABS.contains(scheda) ? scheda : "struttura";
        model.addAttribute("bom", bom);
        model.addAttribute("tab", tab);
        model.addAttribute("vista", Bom.VIEWS.contains(vista) ? vista : Bom.VIEW_PRODUCTION);
        BomCalculator.Explosion standard = calculator.standard(bom);
        model.addAttribute("standard", standard);
        model.addAttribute("configurable", bom.configurable());
        double q = qty != null && qty > 0 ? qty : bom.quantity();
        model.addAttribute("qty", q);
        model.addAttribute("versions", boms.versionsOf(bom.item()));
        model.addAttribute("workstationNames", workstationNames());
        try {
            switch (tab) {
                case "esplosione" -> {
                    BomCalculator.Explosion x = calculator.explode(bom, q,
                            Configuration.of(model.getAttribute("vista").toString()));
                    model.addAttribute("explosion", x);
                    model.addAttribute("nodes", flatten(x.root()));
                }
                case "riepilogo" -> model.addAttribute("summary",
                        calculator.summary(bom, q, Configuration.of(model.getAttribute("vista").toString())));
                case "costi" -> model.addAttribute("costs", calculator.costs(bom, q, Configuration.production()));
                case "tempi" -> model.addAttribute("times", calculator.times(bom, q, Configuration.production()));
                case "fabbisogni" -> {
                    model.addAttribute("requirements", calculator.requirements(bom, q, blank(magazzino),
                            Configuration.production()));
                    model.addAttribute("magazzino", magazzino);
                    model.addAttribute("warehouses", lookups.leafWarehouses());
                }
                case "configuratore" -> configurator(bom, q, params, model);
                default -> {
                    model.addAttribute("whereUsed", boms.whereUsed(bom.item()));
                }
            }
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
        }
        return "gestionale/distinte/vista";
    }

    /**
     * Il questionario come modulo GET: un radio per gruppo ({@code g_<gruppo>}), una casella
     * per accessorio ({@code opt}), un campo per parametro ({@code p_<codice>}).
     */
    private void configurator(Bom bom, double qty, MultiValueMap<String, String> params, Model model) {
        BomCalculator.Questionnaire questionnaire = calculator.questionnaire(bom);
        model.addAttribute("questionnaire", questionnaire);
        model.addAttribute("warehouses", lookups.leafWarehouses());
        boolean submitted = params.containsKey("cfg");
        Set<UUID> chosen = new LinkedHashSet<>();
        Set<UUID> excluded = new LinkedHashSet<>();
        Map<String, Double> values = new LinkedHashMap<>();
        Map<String, String> selected = new LinkedHashMap<>();
        for (BomCalculator.OptionGroup g : questionnaire.groups()) {
            String v = params.getFirst("g_" + g.group());
            if (v != null && !v.isBlank()) {
                chosen.add(uuid(v));
                selected.put(g.group(), v);
            }
        }
        List<String> optional = params.getOrDefault("opt", List.of());
        for (BomCalculator.Option o : questionnaire.optional()) {
            if (optional.contains(o.row().toString())) chosen.add(o.row());
            else if (submitted) excluded.add(o.row());
        }
        for (BomCalculator.ParameterQuestion p : questionnaire.parameters()) {
            String v = params.getFirst("p_" + p.code());
            if (v != null && !v.isBlank()) {
                try {
                    values.put(p.code(), Double.parseDouble(v.replace(',', '.')));
                } catch (NumberFormatException e) {
                    throw new ValidationError("Il parametro " + p.code() + " deve essere un numero");
                }
            }
        }
        model.addAttribute("submitted", submitted);
        model.addAttribute("selected", selected);
        model.addAttribute("optionalChosen", optional);
        model.addAttribute("paramValues", values);
        if (submitted || questionnaire.groups().isEmpty() && questionnaire.optional().isEmpty()
                && questionnaire.parameters().isEmpty()) {
            BomCalculator.Configured configured = calculator.configure(bom, qty,
                    new Configuration(Bom.VIEW_PRODUCTION, chosen, excluded, values, false));
            model.addAttribute("configured", configured);
            model.addAttribute("nodes", flatten(configured.explosion().root()));
        }
    }

    private static UUID uuid(String v) {
        try {
            return UUID.fromString(v);
        } catch (IllegalArgumentException e) {
            throw new ValidationError("Scelta non valida: ricarica la pagina");
        }
    }

    @PostMapping("/distinte/{name}/rilascia")
    @PreAuthorize(OWNER_ONLY)
    public String release(@PathVariable String name, Model model, RedirectAttributes flash) {
        return bomAction(name, flash, () -> boms.release(name, user(model)), "Distinta rilasciata: ora si può produrre");
    }

    @PostMapping("/distinte/{name}/obsoleta")
    @PreAuthorize(OWNER_ONLY)
    public String obsolete(@PathVariable String name, RedirectAttributes flash) {
        return bomAction(name, flash, () -> boms.makeObsolete(name), "Distinta messa da parte (obsoleta)");
    }

    @PostMapping("/distinte/{name}/nuova-versione")
    @PreAuthorize(OWNER_ONLY)
    public String newVersion(@PathVariable String name, Model model, RedirectAttributes flash) {
        try {
            Bom copy = boms.newVersion(name, user(model));
            flash.addFlashAttribute("ok", "Nuova versione in bozza: modificala e rilasciala");
            return "redirect:/gestionale/distinte/" + copy.name() + "/modifica";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/distinte/" + name;
        }
    }

    @PostMapping("/distinte/{name}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deleteBom(@PathVariable String name, RedirectAttributes flash) {
        try {
            boms.delete(name);
            flash.addFlashAttribute("ok", "Distinta " + name + " eliminata");
            return "redirect:/gestionale/distinte";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/distinte/" + name;
        }
    }

    /** Dalla scheda fabbisogni o dal configuratore: ordine in bozza o produzione subito. */
    @PostMapping("/distinte/{name}/produci")
    public String produce(@PathVariable String name, @RequestParam Double qty,
                          @RequestParam(required = false) String magazzino,
                          @RequestParam(required = false) String configurazione,
                          @RequestParam(defaultValue = "bozza") String azione, Model model, RedirectAttributes flash) {
        try {
            WorkOrder.Form form = new WorkOrder.Form(name, qty, blank(magazzino), null, null, blank(configurazione));
            WorkOrder wo = "subito".equals(azione) ? workOrders.produce(form, user(model))
                    : workOrders.create(form, user(model));
            flash.addFlashAttribute("ok", wo.draft()
                    ? "Ordine in bozza: i componenti sono impegnati, il magazzino cambia alla conferma"
                    : "Produzione registrata: componenti scaricati e prodotto caricato");
            return "redirect:/gestionale/produzione/" + wo.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/distinte/" + name + "?scheda=fabbisogni&qty=" + new Fmt().input(qty);
        }
    }

    private String bomAction(String name, RedirectAttributes flash, Supplier<?> action, String message) {
        try {
            action.get();
            flash.addFlashAttribute("ok", message);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/distinte/" + name;
    }

    // =====================================================================
    // Ordini di produzione
    // =====================================================================

    @GetMapping("/produzione")
    public String workOrders(@RequestParam(required = false) String stato, @RequestParam(required = false) String articolo,
                             @RequestParam(required = false) Integer anno, Model model) {
        model.addAttribute("rows", workOrders.list(blank(stato), blank(articolo), anno, 300));
        model.addAttribute("stato", stato);
        model.addAttribute("articolo", articolo);
        model.addAttribute("anno", anno);
        model.addAttribute("released", boms.list(Bom.RELEASED, null, false, null).stream()
                .filter(b -> !b.planning()).toList());
        return "gestionale/produzione/elenco";
    }

    /** Il nuovo ordine parte dalla distinta: si vedono i fabbisogni e si produce da lì. */
    @GetMapping("/produzione/nuovo")
    public String newWorkOrder(@RequestParam String distinta) {
        return "redirect:/gestionale/distinte/" + boms.get(distinta).name() + "?scheda=fabbisogni";
    }

    @GetMapping("/produzione/{name}")
    public String workOrder(@PathVariable String name, Model model) {
        model.addAttribute("wo", workOrders.get(name));
        model.addAttribute("warehouses", lookups.leafWarehouses());
        return "gestionale/produzione/vista";
    }

    /** Modifica della bozza: quantità, magazzino, data e consumi effettivi riga per riga. */
    @PostMapping("/produzione/{name}/modifica")
    public String updateWorkOrder(@PathVariable String name, @RequestParam Double qty,
                                  @RequestParam(required = false) String magazzino,
                                  @RequestParam(required = false) LocalDate data,
                                  @RequestParam(required = false) String note,
                                  @RequestParam MultiValueMap<String, String> params,
                                  @RequestParam(defaultValue = "salva") String azione, Model model,
                                  RedirectAttributes flash) {
        try {
            WorkOrder current = workOrders.get(name);
            List<WorkOrder.ItemUpdate> items = new ArrayList<>();
            boolean qtyChanged = current.qty() != qty;
            for (WorkOrder.Item i : current.items()) {
                String consumed = params.getFirst("consumo_" + i.name());
                String remark = params.getFirst("nota_" + i.name());
                Double value = consumed == null || consumed.isBlank() ? null : Double.parseDouble(consumed.replace(',', '.'));
                // se cambia la quantità, i consumi non toccati si ricalcolano dalla distinta
                if (qtyChanged && value != null && value == i.consumedQty() && i.consumedQty() == i.requiredQty()) {
                    value = null;
                }
                items.add(new WorkOrder.ItemUpdate(i.name(), value, blank(remark)));
            }
            workOrders.update(name, new WorkOrder.Update(qty, blank(magazzino), data, blank(note), items));
            if ("conferma".equals(azione)) {
                workOrders.confirm(name, user(model));
                flash.addFlashAttribute("ok", "Produzione registrata: componenti scaricati e prodotto caricato");
            } else {
                flash.addFlashAttribute("ok", "Ordine aggiornato");
            }
        } catch (NumberFormatException e) {
            flash.addFlashAttribute("error", "Le quantità consumate devono essere numeri");
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/produzione/" + name;
    }

    @PostMapping("/produzione/{name}/conferma")
    public String confirm(@PathVariable String name, Model model, RedirectAttributes flash) {
        return woAction(name, flash, () -> workOrders.confirm(name, user(model)),
                "Produzione registrata: componenti scaricati e prodotto caricato");
    }

    @PostMapping("/produzione/{name}/storna")
    @PreAuthorize(OWNER_ONLY)
    public String reverse(@PathVariable String name, @RequestParam(required = false) String motivo, Model model,
                          RedirectAttributes flash) {
        return woAction(name, flash, () -> workOrders.reverse(name, motivo, user(model)),
                "Produzione stornata: il magazzino è tornato com'era");
    }

    @PostMapping("/produzione/{name}/elimina")
    public String deleteWorkOrder(@PathVariable String name, RedirectAttributes flash) {
        try {
            workOrders.delete(name);
            flash.addFlashAttribute("ok", "Ordine " + name + " eliminato: gli impegni sono liberati");
            return "redirect:/gestionale/produzione";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/produzione/" + name;
        }
    }

    private String woAction(String name, RedirectAttributes flash, Supplier<?> action, String message) {
        try {
            action.get();
            flash.addFlashAttribute("ok", message);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/produzione/" + name;
    }

    // =====================================================================
    // Piano dei fabbisogni
    // =====================================================================

    @GetMapping("/piano")
    public String plan(Model model) {
        model.addAttribute("lines", List.of());
        model.addAttribute("demand", List.of(new String[]{"", ""}, new String[]{"", ""}, new String[]{"", ""}));
        return planPage(model, null, true, true, true);
    }

    @PostMapping("/piano")
    public String calculatePlan(@RequestParam(name = "articolo", required = false) List<String> codes,
                                @RequestParam(name = "quantita", required = false) List<String> quantities,
                                @RequestParam(required = false) String magazzino,
                                @RequestParam(defaultValue = "false") boolean netto,
                                @RequestParam(defaultValue = "false") boolean impegnato,
                                @RequestParam(defaultValue = "false") boolean sicurezza, Model model) {
        List<BomStructure.Demand> demand = new ArrayList<>();
        List<String[]> typed = new ArrayList<>();
        codes = codes == null ? List.of() : codes;
        quantities = quantities == null ? List.of() : quantities;
        try {
            for (int i = 0; i < codes.size(); i++) {
                String code = blank(codes.get(i));
                String qty = i < quantities.size() ? blank(quantities.get(i)) : null;
                typed.add(new String[]{code == null ? "" : code, qty == null ? "" : qty});
                if (code == null && qty == null) continue;
                if (code == null || qty == null) {
                    throw new ValidationError("Ogni riga del piano vuole articolo e quantità");
                }
                demand.add(new BomStructure.Demand(code, Double.parseDouble(qty.replace(',', '.'))));
            }
            if (demand.isEmpty()) throw new ValidationError("Scrivi almeno un articolo da produrre");
            List<BomStructure.PlanLine> lines = structure.plan(demand, blank(magazzino), netto, impegnato, sicurezza);
            model.addAttribute("lines", lines);
            model.addAttribute("counts", BomStructure.counts(lines));
        } catch (NumberFormatException e) {
            model.addAttribute("error", "Le quantità devono essere numeri");
            model.addAttribute("lines", List.of());
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("lines", List.of());
        }
        typed.add(new String[]{"", ""});
        model.addAttribute("demand", typed);
        return planPage(model, magazzino, netto, impegnato, sicurezza);
    }

    private String planPage(Model model, String warehouse, boolean net, boolean reserved, boolean safety) {
        model.addAttribute("magazzino", warehouse);
        model.addAttribute("netto", net);
        model.addAttribute("impegnato", reserved);
        model.addAttribute("sicurezza", safety);
        model.addAttribute("warehouses", lookups.leafWarehouses());
        model.addAttribute("itemOptions", boms.list(Bom.RELEASED, null, false, null));
        return "gestionale/piano";
    }

    // =====================================================================
    // Centri di lavoro
    // =====================================================================

    @GetMapping("/centri-lavoro")
    public String workstations(Model model) {
        model.addAttribute("rows", workstations.list(true));
        return "gestionale/centri-lavoro";
    }

    @PostMapping("/centri-lavoro")
    @PreAuthorize(OWNER_ONLY)
    public String saveWorkstation(@RequestParam String codice, @RequestParam(required = false) String nome,
                                  @RequestParam(required = false) String reparto,
                                  @RequestParam(defaultValue = "false") boolean esterno,
                                  @RequestParam(required = false) Double costoOra,
                                  @RequestParam(required = false) Double costoPezzo,
                                  @RequestParam(defaultValue = "false") boolean disattivo,
                                  @RequestParam(required = false) String descrizione,
                                  @RequestParam(defaultValue = "false") boolean modifica, RedirectAttributes flash) {
        try {
            workstations.save(new WorkstationService.Workstation(codice, blank(nome), blank(reparto), esterno,
                    costoOra == null ? 0 : costoOra, costoPezzo == null ? 0 : costoPezzo, disattivo,
                    blank(descrizione)), !modifica);
            flash.addFlashAttribute("ok", modifica ? "Centro di lavoro aggiornato" : "Centro di lavoro aggiunto");
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/centri-lavoro";
    }

    @PostMapping("/centri-lavoro/{name}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deleteWorkstation(@PathVariable String name, RedirectAttributes flash) {
        try {
            workstations.delete(name);
            flash.addFlashAttribute("ok", "Centro di lavoro eliminato");
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/centri-lavoro";
    }

    // =====================================================================

    /** L'albero in ordine di lettura (padre, poi i figli): una riga di tabella per nodo. */
    static List<BomCalculator.Node> flatten(BomCalculator.Node root) {
        List<BomCalculator.Node> out = new ArrayList<>();
        java.util.ArrayDeque<BomCalculator.Node> stack = new java.util.ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            BomCalculator.Node n = stack.pop();
            out.add(n);
            List<BomCalculator.Node> children = n.children() == null ? List.of() : n.children();
            for (int i = children.size() - 1; i >= 0; i--) stack.push(children.get(i));
        }
        return out;
    }

    private Map<String, String> workstationNames() {
        Map<String, String> names = new LinkedHashMap<>();
        workstations.list(true).forEach(w -> names.put(w.name(), w.workstationName()));
        return names;
    }

    private static String user(Model model) {
        return ((WebUser) model.getAttribute("user")).subject();
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
