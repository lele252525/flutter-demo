package it.appnegozi.shop.erp.api;

import it.appnegozi.shop.erp.stock.batch.BatchService;
import it.appnegozi.shop.erp.stock.report.PlanningReports;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
import it.appnegozi.shop.erp.stock.variant.ItemAttributeService;
import it.appnegozi.shop.erp.stock.variant.ItemVariantService;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * API del magazzino avanzato: lotti e scadenze, numeri di serie, attributi e
 * varianti, riordino, quantità previste e anzianità della merce.
 */
@RestController
@RequestMapping("/api/manage/erp")
public class StockTrackingController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final BatchService batches;
    private final SerialNoService serials;
    private final ItemAttributeService attributes;
    private final ItemVariantService variants;
    private final PlanningReports reports;
    private final it.appnegozi.shop.erp.stock.StockSettingsRepository settings;

    public StockTrackingController(BatchService batches, SerialNoService serials, ItemAttributeService attributes,
                                   ItemVariantService variants, PlanningReports reports,
                                   it.appnegozi.shop.erp.stock.StockSettingsRepository settings) {
        this.batches = batches;
        this.serials = serials;
        this.attributes = attributes;
        this.variants = variants;
        this.reports = reports;
        this.settings = settings;
    }

    // ---------- Lotti ----------

    /**
     * Lotti con giacenza per magazzino. {@code expiring_days}: solo quelli che scadono entro
     * quei giorni (scaduti compresi); {@code expiring=true}: entro i giorni di preavviso delle
     * impostazioni; {@code include_empty}: anche quelli finiti.
     */
    @GetMapping("/batches")
    public List<BatchService.BatchStock> batches(@RequestParam(required = false) String item,
                                                 @RequestParam(required = false) String warehouse,
                                                 @RequestParam(name = "expiring_days", required = false) Integer days,
                                                 @RequestParam(defaultValue = "false") boolean expiring,
                                                 @RequestParam(name = "include_empty", defaultValue = "false") boolean empty) {
        if (expiring && days == null) days = settings.get().expiryWarningDaysOrDefault();
        return batches.stock(item, warehouse, days, empty);
    }

    @GetMapping("/batches/{name}")
    public BatchService.Batch batch(@PathVariable String name) {
        return batches.get(name);
    }

    public record BatchForm(String item, String name, LocalDate manufacturingDate, LocalDate expiryDate,
                            String description, Boolean disabled) {
    }

    @PostMapping("/batches")
    @ResponseStatus(HttpStatus.CREATED)
    public BatchService.Batch createBatch(@RequestBody BatchForm form) {
        return batches.create(form.item(), form.name(), form.manufacturingDate(), form.expiryDate(), null, null);
    }

    @PutMapping("/batches/{name}")
    public BatchService.Batch updateBatch(@PathVariable String name, @RequestBody BatchForm form) {
        return batches.update(name, form.manufacturingDate(), form.expiryDate(), form.description(),
                Boolean.TRUE.equals(form.disabled()));
    }

    // ---------- Numeri di serie ----------

    @GetMapping("/serial-nos")
    public List<SerialNoService.SerialNo> serialNos(@RequestParam(required = false) String item,
                                                    @RequestParam(required = false) String warehouse,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String q,
                                                    @RequestParam(defaultValue = "500") int limit) {
        return serials.list(item, warehouse, status, q, limit);
    }

    public record SerialDetail(SerialNoService.SerialNo serialNo, List<SerialNoService.Movement> history) {
    }

    @GetMapping("/serial-nos/{name}")
    public SerialDetail serialNo(@PathVariable String name) {
        return new SerialDetail(serials.get(name), serials.history(name));
    }

    public record SerialForm(LocalDate warrantyExpiryDate, String description) {
    }

    @PutMapping("/serial-nos/{name}")
    public SerialDetail updateSerialNo(@PathVariable String name, @RequestBody SerialForm form) {
        serials.update(name, form.warrantyExpiryDate(), form.description());
        return serialNo(name);
    }

    // ---------- Attributi e varianti ----------

    @GetMapping("/item-attributes")
    public List<ItemAttributeService.ItemAttribute> itemAttributes() {
        return attributes.list();
    }

    @PostMapping("/item-attributes")
    @PreAuthorize(OWNER_ONLY)
    public ItemAttributeService.ItemAttribute saveItemAttribute(@RequestBody ItemAttributeService.ItemAttribute form) {
        return attributes.save(form);
    }

    @DeleteMapping("/item-attributes/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItemAttribute(@PathVariable String name) {
        attributes.delete(name);
    }

    /** Crea le varianti del modello: {"attributes": {"Taglia": ["S","M"], "Colore": ["Nero"]}}. */
    public record VariantsForm(Map<String, List<String>> attributes) {
    }

    @PostMapping("/items/{code}/variants")
    public ItemVariantService.Result createVariants(@PathVariable String code, @RequestBody VariantsForm form,
                                                    @AuthenticationPrincipal Jwt user) {
        return variants.createVariants(code, form.attributes(), user.getSubject());
    }

    // ---------- Report ----------

    @GetMapping("/reports/reorder")
    public List<PlanningReports.ReorderRow> reorder(@RequestParam(name = "item_group", required = false) String group,
                                                    @RequestParam(required = false) String warehouse) {
        return reports.reorder(group, warehouse);
    }

    @GetMapping("/reports/projected-qty")
    public List<PlanningReports.ProjectedRow> projected(@RequestParam(required = false) String item,
                                                        @RequestParam(name = "item_group", required = false) String group,
                                                        @RequestParam(required = false) String warehouse,
                                                        @RequestParam(name = "only_shortage", defaultValue = "false")
                                                        boolean onlyShortage) {
        return reports.projected(item, group, warehouse, onlyShortage);
    }

    @GetMapping("/reports/stock-ageing")
    public List<PlanningReports.AgeingRow> ageing(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "item_group", required = false) String group,
            @RequestParam(required = false) String warehouse,
            @RequestParam(defaultValue = "30") int range1, @RequestParam(defaultValue = "60") int range2,
            @RequestParam(defaultValue = "90") int range3) {
        return reports.ageing(date, group, warehouse, range1, range2, range3);
    }
}
