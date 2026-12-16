package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.reconciliation.StockReconciliation;
import it.appnegozi.shop.erp.stock.reconciliation.StockReconciliationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Inventari nel gestionale web. */
@Controller
@RequestMapping("/gestionale/inventari")
public class ReconciliationWebController {

    private final StockReconciliationService reconciliations;
    private final ItemRepository items;
    private final Lookups lookups;

    public ReconciliationWebController(StockReconciliationService reconciliations, ItemRepository items, Lookups lookups) {
        this.reconciliations = reconciliations;
        this.items = items;
        this.lookups = lookups;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Integer stato, Model model) {
        model.addAttribute("rows", reconciliations.list(stato, 200));
        model.addAttribute("stato", stato);
        return "gestionale/inventari/elenco";
    }

    @GetMapping("/nuovo")
    public String newReconciliation(@RequestParam(defaultValue = "false") boolean iniziale, Model model) {
        DocumentWebForm form = new DocumentWebForm();
        form.setPurpose(iniziale ? StockReconciliation.OPENING_STOCK : StockReconciliation.STOCK_RECONCILIATION);
        form.setToWarehouse(lookups.leafWarehouses().isEmpty() ? null : lookups.leafWarehouses().getFirst().name());
        model.addAttribute("form", form.withBlankRows(8));
        return formPage(model, null);
    }

    @PostMapping("/nuovo")
    public String create(@ModelAttribute("form") DocumentWebForm form, @RequestParam(defaultValue = "bozza") String azione,
                         Model model, RedirectAttributes flash) {
        try {
            String owner = ((WebUser) model.getAttribute("user")).subject();
            StockReconciliation reco = "conferma".equals(azione)
                    ? reconciliations.createAndSubmit(toForm(form), owner)
                    : reconciliations.create(toForm(form), owner);
            flash.addFlashAttribute("ok", reco.docstatus() == 1 ? "Inventario confermato: le giacenze ora sono quelle contate"
                    : "Bozza salvata: le giacenze cambieranno quando la confermi");
            return "redirect:/gestionale/inventari/" + reco.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return formPage(model, null);
        }
    }

    @GetMapping("/{name}")
    public String view(@PathVariable String name, Model model) {
        model.addAttribute("doc", reconciliations.get(name));
        return "gestionale/inventari/vista";
    }

    @GetMapping("/{name}/modifica")
    public String edit(@PathVariable String name, Model model) {
        StockReconciliation reco = reconciliations.get(name);
        if (reco.docstatus() != 0) return "redirect:/gestionale/inventari/" + name;
        DocumentWebForm form = new DocumentWebForm();
        form.setPurpose(reco.purpose());
        form.setSetPostingTime(reco.setPostingTime());
        form.setPostingDate(reco.postingDate());
        form.setPostingTime(reco.postingTime());
        form.setToWarehouse(reco.setWarehouse());
        form.setRemarks(reco.remarks());
        for (StockReconciliation.Detail d : reco.items()) {
            DocumentWebForm.Row row = new DocumentWebForm.Row();
            row.setItem(d.itemCode());
            row.setWarehouse(d.warehouse());
            row.setQty(d.qty());
            row.setRate(d.valuationRate());
            row.setBatchNo(d.batchNo());
            row.setExpiryDate(d.expiryDate());
            row.setSerialNo(d.serialNo());
            form.getRows().add(row);
        }
        model.addAttribute("form", form.withBlankRows(3));
        return formPage(model, reco);
    }

    @PostMapping("/{name}/modifica")
    public String update(@PathVariable String name, @ModelAttribute("form") DocumentWebForm form,
                         @RequestParam(defaultValue = "bozza") String azione, Model model, RedirectAttributes flash) {
        StockReconciliation reco = reconciliations.get(name);
        try {
            reconciliations.update(name, toForm(form));
            if ("conferma".equals(azione)) {
                reconciliations.submit(name);
                flash.addFlashAttribute("ok", "Inventario confermato: le giacenze ora sono quelle contate");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/inventari/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return formPage(model, reco);
        }
    }

    @PostMapping("/{name}/conferma")
    public String submit(@PathVariable String name, RedirectAttributes flash) {
        return act(name, flash, () -> reconciliations.submit(name), "Inventario confermato: le giacenze ora sono quelle contate");
    }

    @PostMapping("/{name}/annulla")
    @PreAuthorize("hasRole('OWNER')")
    public String cancel(@PathVariable String name, RedirectAttributes flash) {
        return act(name, flash, () -> reconciliations.cancel(name), "Inventario annullato");
    }

    @PostMapping("/{name}/elimina")
    public String delete(@PathVariable String name, RedirectAttributes flash) {
        try {
            reconciliations.delete(name);
            flash.addFlashAttribute("ok", "Inventario " + name + " eliminato");
            return "redirect:/gestionale/inventari";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/inventari/" + name;
        }
    }

    private String act(String name, RedirectAttributes flash, Runnable action, String message) {
        try {
            action.run();
            flash.addFlashAttribute("ok", message);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/inventari/" + name;
    }

    private String formPage(Model model, StockReconciliation reco) {
        lookups.forDocuments(model);
        model.addAttribute("doc", reco);
        return "gestionale/inventari/modulo";
    }

    private StockReconciliation.Form toForm(DocumentWebForm form) {
        List<StockReconciliation.Row> rows = form.filledRows().stream().map(r -> {
            String typed = r.getItem() == null ? null : r.getItem().strip();
            boolean isCode = typed != null && items.find(typed).isPresent();
            return new StockReconciliation.Row(isCode ? typed : null, isCode ? null : typed, r.getWarehouse(),
                    r.getQty(), r.getRate(), r.getBatchNo(), r.getExpiryDate(), r.getSerialNo());
        }).toList();
        return new StockReconciliation.Form(form.getPurpose(), form.isSetPostingTime(), form.getPostingDate(),
                form.getPostingTime(), form.getToWarehouse(), form.getRemarks(), rows);
    }
}
