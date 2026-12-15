package it.appnegozi.shop.erp.api;

import it.appnegozi.shop.erp.stock.entry.StockEntry;
import it.appnegozi.shop.erp.stock.entry.StockEntryRepository;
import it.appnegozi.shop.erp.stock.entry.StockEntryService;
import it.appnegozi.shop.erp.stock.reconciliation.StockReconciliation;
import it.appnegozi.shop.erp.stock.reconciliation.StockReconciliationRepository;
import it.appnegozi.shop.erp.stock.reconciliation.StockReconciliationService;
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

import java.util.List;

/**
 * Documenti di magazzino: movimenti e inventari. Bozza → conferma → annullo,
 * come in ERPNext. Con {@code ?submit=true} la creazione conferma subito.
 */
@RestController
@RequestMapping("/api/manage/erp")
public class StockDocumentController {

    private final StockEntryService entries;
    private final StockReconciliationService reconciliations;

    public StockDocumentController(StockEntryService entries, StockReconciliationService reconciliations) {
        this.entries = entries;
        this.reconciliations = reconciliations;
    }

    // ---------- Movimenti ----------

    @GetMapping("/stock-entries")
    public List<StockEntryRepository.Summary> stockEntries(@RequestParam(required = false) String purpose,
                                                           @RequestParam(required = false) Integer docstatus,
                                                           @RequestParam(required = false) String item,
                                                           @RequestParam(defaultValue = "100") int limit) {
        return entries.list(purpose, docstatus, item, limit);
    }

    @GetMapping("/stock-entries/{name}")
    public StockEntry stockEntry(@PathVariable String name) {
        return entries.get(name);
    }

    @PostMapping("/stock-entries")
    @ResponseStatus(HttpStatus.CREATED)
    public StockEntry createStockEntry(@RequestBody StockEntry.Form form,
                                       @RequestParam(defaultValue = "false") boolean submit,
                                       @AuthenticationPrincipal Jwt user) {
        return submit ? entries.createAndSubmit(form, user.getSubject()) : entries.create(form, user.getSubject());
    }

    @PutMapping("/stock-entries/{name}")
    public StockEntry updateStockEntry(@PathVariable String name, @RequestBody StockEntry.Form form) {
        return entries.update(name, form);
    }

    @PostMapping("/stock-entries/{name}/submit")
    public StockEntry submitStockEntry(@PathVariable String name) {
        return entries.submit(name);
    }

    @PostMapping("/stock-entries/{name}/cancel")
    @PreAuthorize("hasRole('OWNER')")
    public StockEntry cancelStockEntry(@PathVariable String name) {
        return entries.cancel(name);
    }

    @DeleteMapping("/stock-entries/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStockEntry(@PathVariable String name) {
        entries.delete(name);
    }

    // ---------- Inventari ----------

    @GetMapping("/stock-reconciliations")
    public List<StockReconciliationRepository.Summary> reconciliations(@RequestParam(required = false) Integer docstatus,
                                                                       @RequestParam(defaultValue = "100") int limit) {
        return reconciliations.list(docstatus, limit);
    }

    @GetMapping("/stock-reconciliations/{name}")
    public StockReconciliation reconciliation(@PathVariable String name) {
        return reconciliations.get(name);
    }

    @PostMapping("/stock-reconciliations")
    @ResponseStatus(HttpStatus.CREATED)
    public StockReconciliation createReconciliation(@RequestBody StockReconciliation.Form form,
                                                    @RequestParam(defaultValue = "false") boolean submit,
                                                    @AuthenticationPrincipal Jwt user) {
        return submit ? reconciliations.createAndSubmit(form, user.getSubject())
                : reconciliations.create(form, user.getSubject());
    }

    @PutMapping("/stock-reconciliations/{name}")
    public StockReconciliation updateReconciliation(@PathVariable String name,
                                                    @RequestBody StockReconciliation.Form form) {
        return reconciliations.update(name, form);
    }

    @PostMapping("/stock-reconciliations/{name}/submit")
    public StockReconciliation submitReconciliation(@PathVariable String name) {
        return reconciliations.submit(name);
    }

    @PostMapping("/stock-reconciliations/{name}/cancel")
    @PreAuthorize("hasRole('OWNER')")
    public StockReconciliation cancelReconciliation(@PathVariable String name) {
        return reconciliations.cancel(name);
    }

    @DeleteMapping("/stock-reconciliations/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReconciliation(@PathVariable String name) {
        reconciliations.delete(name);
    }
}
