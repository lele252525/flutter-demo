package it.appnegozi.shop.erp.api;

import it.appnegozi.shop.erp.manufacturing.Bom;
import it.appnegozi.shop.erp.manufacturing.BomCalculator;
import it.appnegozi.shop.erp.manufacturing.BomRepository;
import it.appnegozi.shop.erp.manufacturing.BomService;
import it.appnegozi.shop.erp.manufacturing.BomStructure;
import it.appnegozi.shop.erp.manufacturing.Configuration;
import it.appnegozi.shop.erp.manufacturing.ItemFacts;
import it.appnegozi.shop.erp.manufacturing.WorkOrder;
import it.appnegozi.shop.erp.manufacturing.WorkOrderService;
import it.appnegozi.shop.erp.manufacturing.WorkstationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * API di distinta base e produzione: centri di lavoro, distinte (bozza, rilascio, versioni),
 * calcoli (esplosione, costi, tempi, fabbisogni, configuratore), analisi di struttura e
 * ordini di produzione.
 */
@RestController
@RequestMapping("/api/manage/erp")
public class ManufacturingController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final WorkstationService workstations;
    private final BomService boms;
    private final BomCalculator calculator;
    private final BomStructure structure;
    private final WorkOrderService workOrders;
    private final ItemFacts itemFacts;

    public ManufacturingController(WorkstationService workstations, BomService boms, BomCalculator calculator,
                                   BomStructure structure, WorkOrderService workOrders, ItemFacts itemFacts) {
        this.workstations = workstations;
        this.boms = boms;
        this.calculator = calculator;
        this.structure = structure;
        this.workOrders = workOrders;
        this.itemFacts = itemFacts;
    }

    // ---------- impostazioni ----------

    public record ManufacturingSettings(String bomCostBasis) {
    }

    @GetMapping("/manufacturing-settings")
    public ManufacturingSettings settings() {
        return new ManufacturingSettings(itemFacts.costBasis());
    }

    @PutMapping("/manufacturing-settings")
    @PreAuthorize(OWNER_ONLY)
    public ManufacturingSettings saveSettings(@RequestBody ManufacturingSettings body) {
        itemFacts.saveCostBasis(body.bomCostBasis());
        return settings();
    }

    // ---------- centri di lavoro ----------

    @GetMapping("/workstations")
    public List<WorkstationService.Workstation> workstations(@RequestParam(defaultValue = "false") boolean all) {
        return workstations.list(all);
    }

    @PostMapping("/workstations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(OWNER_ONLY)
    public WorkstationService.Workstation createWorkstation(@RequestBody WorkstationService.Workstation body) {
        return workstations.save(body, true);
    }

    @PutMapping("/workstations/{name}")
    @PreAuthorize(OWNER_ONLY)
    public WorkstationService.Workstation updateWorkstation(@PathVariable String name,
                                                            @RequestBody WorkstationService.Workstation body) {
        return workstations.save(new WorkstationService.Workstation(name, body.workstationName(), body.department(),
                body.isExternal(), body.hourRate(), body.pieceRate(), body.disabled(), body.description()), false);
    }

    @DeleteMapping("/workstations/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(OWNER_ONLY)
    public void deleteWorkstation(@PathVariable String name) {
        workstations.delete(name);
    }

    // ---------- distinte ----------

    @GetMapping("/boms")
    public List<Bom.Summary> boms(@RequestParam(required = false) String status,
                                  @RequestParam(required = false) String group,
                                  @RequestParam(name = "without_group", defaultValue = "false") boolean withoutGroup,
                                  @RequestParam(required = false) String q) {
        return boms.list(status, group, withoutGroup, q);
    }

    /** Scheda: la distinta con costo e tempi per pezzo sul lotto standard. */
    public record BomDetail(Bom bom, boolean configurable, double standardCost, double materialCostPerUnit,
                            double labourCostPerUnit, double minutesPerUnit, int cumulativeLeadTime) {
    }

    @GetMapping("/boms/{name}")
    public BomDetail bom(@PathVariable String name) {
        return detail(boms.get(name));
    }

    BomDetail detail(Bom bom) {
        BomCalculator.Explosion x = calculator.standard(bom);
        double q = x.quantity();
        return new BomDetail(bom, bom.configurable(), x.unitCost(), round4(x.materialCost() / q),
                round4(x.labourCost() / q), round4((x.setupMinutes() + x.runMinutes()) / q), x.cumulativeLeadTime());
    }

    private static double round4(double v) {
        return Math.round(v * 10000) / 10000.0;
    }

    @PostMapping("/boms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(OWNER_ONLY)
    public BomDetail createBom(@RequestBody Bom.Form body, @AuthenticationPrincipal Jwt user) {
        return detail(boms.create(body, user.getSubject()));
    }

    @PutMapping("/boms/{name}")
    @PreAuthorize(OWNER_ONLY)
    public BomDetail updateBom(@PathVariable String name, @RequestBody Bom.Form body) {
        return detail(boms.update(name, body));
    }

    @PostMapping("/boms/{name}/release")
    @PreAuthorize(OWNER_ONLY)
    public BomDetail release(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return detail(boms.release(name, user.getSubject()));
    }

    @PostMapping("/boms/{name}/obsolete")
    @PreAuthorize(OWNER_ONLY)
    public BomDetail obsolete(@PathVariable String name) {
        return detail(boms.makeObsolete(name));
    }

    @PostMapping("/boms/{name}/new-version")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(OWNER_ONLY)
    public BomDetail newVersion(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return detail(boms.newVersion(name, user.getSubject()));
    }

    @DeleteMapping("/boms/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(OWNER_ONLY)
    public void deleteBom(@PathVariable String name) {
        boms.delete(name);
    }

    // ---------- calcoli ----------

    private static Configuration config(String view, boolean complete, String chosen, String excluded, String params) {
        return new Configuration(view, new LinkedHashSet<>(Configuration.ids(chosen)),
                new LinkedHashSet<>(Configuration.ids(excluded)), Configuration.parameters(params), complete);
    }

    private double qtyOrStandard(Bom bom, Double qty) {
        return qty == null ? bom.quantity() : qty;
    }

    @GetMapping("/boms/{name}/explosion")
    public BomCalculator.Explosion explosion(@PathVariable String name, @RequestParam(required = false) Double qty,
                                             @RequestParam(defaultValue = "Production") String view,
                                             @RequestParam(defaultValue = "false") boolean complete) {
        Bom bom = boms.get(name);
        return calculator.explode(bom, qty == null ? 1 : qty, config(view, complete, null, null, null));
    }

    @GetMapping("/boms/{name}/summary")
    public BomCalculator.ExplodedSummary summary(@PathVariable String name, @RequestParam(required = false) Double qty,
                                                 @RequestParam(defaultValue = "Production") String view) {
        Bom bom = boms.get(name);
        return calculator.summary(bom, qty == null ? 1 : qty, Configuration.of(view));
    }

    @GetMapping("/boms/{name}/costs")
    public BomCalculator.CostAnalysis costs(@PathVariable String name, @RequestParam(required = false) Double qty) {
        Bom bom = boms.get(name);
        return calculator.costs(bom, qtyOrStandard(bom, qty), Configuration.production());
    }

    @GetMapping("/boms/{name}/times")
    public BomCalculator.TimeAnalysis times(@PathVariable String name, @RequestParam(required = false) Double qty) {
        Bom bom = boms.get(name);
        return calculator.times(bom, qtyOrStandard(bom, qty), Configuration.production());
    }

    @GetMapping("/boms/{name}/requirements")
    public BomCalculator.Requirements requirements(@PathVariable String name,
                                                   @RequestParam(required = false) Double qty,
                                                   @RequestParam(required = false) String warehouse) {
        return calculator.requirements(boms.get(name), qty == null ? 1 : qty,
                warehouse == null || warehouse.isBlank() ? null : warehouse, Configuration.production());
    }

    @GetMapping("/boms/{name}/questionnaire")
    public BomCalculator.Questionnaire questionnaire(@PathVariable String name) {
        return calculator.questionnaire(boms.get(name));
    }

    @GetMapping("/boms/{name}/configure")
    public BomCalculator.Configured configure(@PathVariable String name, @RequestParam(required = false) Double qty,
                                              @RequestParam(required = false) String chosen,
                                              @RequestParam(required = false) String excluded,
                                              @RequestParam(required = false) String params) {
        return calculator.configure(boms.get(name), qty == null ? 1 : qty,
                config(Bom.VIEW_PRODUCTION, false, chosen, excluded, params));
    }

    /** Produzione veloce dalla distinta: ordine creato e confermato insieme. */
    @PostMapping("/boms/{name}/produce")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkOrder produce(@PathVariable String name, @RequestBody WorkOrder.Form body,
                             @AuthenticationPrincipal Jwt user) {
        return workOrders.produce(new WorkOrder.Form(name, body.qty(), body.warehouse(), body.postingDate(),
                body.remarks(), body.configuration()), user.getSubject());
    }

    // ---------- struttura ----------

    @GetMapping("/boms/low-level-codes")
    public List<BomStructure.LowLevel> lowLevelCodes() {
        return structure.lowLevelCodes();
    }

    @GetMapping("/boms/where-used/{item}")
    public List<BomRepository.Usage> whereUsed(@PathVariable String item) {
        return boms.whereUsed(item);
    }

    @GetMapping("/boms/implosion/{item}")
    public List<BomStructure.Ancestor> implosion(@PathVariable String item) {
        return structure.implosion(item);
    }

    @GetMapping("/boms/deletion-analysis/{item}")
    public BomStructure.DeletionAnalysis deletionAnalysis(@PathVariable String item) {
        return structure.deletionAnalysis(item);
    }

    @GetMapping("/boms/duplicates")
    public List<BomStructure.DuplicateGroup> duplicates() {
        return structure.duplicates();
    }

    public record PlanRequest(List<BomStructure.Demand> demand, String warehouse, Boolean net, Boolean subtractReserved,
                              Boolean subtractSafety) {
    }

    @PostMapping("/boms/plan")
    public List<BomStructure.PlanLine> plan(@RequestBody PlanRequest body) {
        return structure.plan(body.demand(), body.warehouse() == null || body.warehouse().isBlank() ? null : body.warehouse(),
                !Boolean.FALSE.equals(body.net()), !Boolean.FALSE.equals(body.subtractReserved()),
                !Boolean.FALSE.equals(body.subtractSafety()));
    }

    // ---------- ordini di produzione ----------

    @GetMapping("/work-orders")
    public List<WorkOrder.Summary> workOrders(@RequestParam(required = false) String status,
                                              @RequestParam(required = false) String item,
                                              @RequestParam(required = false) Integer year,
                                              @RequestParam(defaultValue = "100") int limit) {
        return workOrders.list(status, item, year, limit);
    }

    @GetMapping("/work-orders/{name}")
    public WorkOrder workOrder(@PathVariable String name) {
        return workOrders.get(name);
    }

    @PostMapping("/work-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkOrder createWorkOrder(@RequestBody WorkOrder.Form body, @AuthenticationPrincipal Jwt user) {
        return workOrders.create(body, user.getSubject());
    }

    @PutMapping("/work-orders/{name}")
    public WorkOrder updateWorkOrder(@PathVariable String name, @RequestBody WorkOrder.Update body) {
        return workOrders.update(name, body);
    }

    @DeleteMapping("/work-orders/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorkOrder(@PathVariable String name) {
        workOrders.delete(name);
    }

    @PostMapping("/work-orders/{name}/confirm")
    public WorkOrder confirm(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return workOrders.confirm(name, user.getSubject());
    }

    public record Reversal(String reason) {
    }

    @PostMapping("/work-orders/{name}/reverse")
    @PreAuthorize(OWNER_ONLY)
    public WorkOrder reverse(@PathVariable String name, @RequestBody Reversal body, @AuthenticationPrincipal Jwt user) {
        return workOrders.reverse(name, body.reason(), user.getSubject());
    }
}
