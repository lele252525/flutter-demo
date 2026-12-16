package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.entry.StockEntry;
import it.appnegozi.shop.erp.stock.entry.StockEntryService;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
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
import java.util.Map;

/** Movimenti di magazzino nel gestionale web: carico, scarico, trasferimento. */
@Controller
@RequestMapping("/gestionale/movimenti")
public class StockEntryWebController {

    /** Le parole nell'indirizzo (…/nuovo?tipo=carico) e i tipi di ERPNext. */
    static final Map<String, String> TYPES = Map.of(
            "carico", StockEntry.MATERIAL_RECEIPT,
            "scarico", StockEntry.MATERIAL_ISSUE,
            "trasferimento", StockEntry.MATERIAL_TRANSFER);

    private final StockEntryService entries;
    private final ItemRepository items;
    private final Lookups lookups;

    public StockEntryWebController(StockEntryService entries, ItemRepository items, Lookups lookups) {
        this.entries = entries;
        this.items = items;
        this.lookups = lookups;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String tipo, @RequestParam(required = false) Integer stato,
                       Model model) {
        model.addAttribute("rows", entries.list(tipo == null ? null : TYPES.get(tipo), stato, null, 200));
        model.addAttribute("tipo", tipo);
        model.addAttribute("stato", stato);
        return "gestionale/movimenti/elenco";
    }

    @GetMapping("/nuovo")
    public String newEntry(@RequestParam(defaultValue = "carico") String tipo, Model model) {
        DocumentWebForm form = new DocumentWebForm();
        form.setPurpose(TYPES.getOrDefault(tipo, StockEntry.MATERIAL_RECEIPT));
        String main = lookups.leafWarehouses().isEmpty() ? null : lookups.leafWarehouses().getFirst().name();
        if (!StockEntry.MATERIAL_ISSUE.equals(form.getPurpose())) form.setToWarehouse(main);
        if (!StockEntry.MATERIAL_RECEIPT.equals(form.getPurpose())) form.setFromWarehouse(main);
        if (StockEntry.MATERIAL_TRANSFER.equals(form.getPurpose())) form.setToWarehouse(null);
        model.addAttribute("form", form.withBlankRows(5));
        return formPage(model, null);
    }

    @PostMapping("/nuovo")
    public String create(@ModelAttribute("form") DocumentWebForm form, @RequestParam(defaultValue = "bozza") String azione,
                         Model model, RedirectAttributes flash) {
        try {
            String owner = ((WebUser) model.getAttribute("user")).subject();
            StockEntry entry = "conferma".equals(azione)
                    ? entries.createAndSubmit(toForm(form), owner)
                    : entries.create(toForm(form), owner);
            flash.addFlashAttribute("ok", entry.docstatus() == 1 ? "Movimento confermato: il magazzino è aggiornato"
                    : "Bozza salvata: il magazzino cambierà quando la confermi");
            return "redirect:/gestionale/movimenti/" + entry.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return formPage(model, null);
        }
    }

    @GetMapping("/{name}")
    public String view(@PathVariable String name, Model model) {
        model.addAttribute("doc", entries.get(name));
        return "gestionale/movimenti/vista";
    }

    @GetMapping("/{name}/modifica")
    public String edit(@PathVariable String name, Model model) {
        StockEntry entry = entries.get(name);
        if (entry.docstatus() != 0) return "redirect:/gestionale/movimenti/" + name;
        model.addAttribute("form", fromEntry(entry).withBlankRows(3));
        return formPage(model, entry);
    }

    @PostMapping("/{name}/modifica")
    public String update(@PathVariable String name, @ModelAttribute("form") DocumentWebForm form,
                         @RequestParam(defaultValue = "bozza") String azione, Model model, RedirectAttributes flash) {
        StockEntry entry = entries.get(name);
        try {
            entries.update(name, toForm(form));
            if ("conferma".equals(azione)) {
                entries.submit(name);
                flash.addFlashAttribute("ok", "Movimento confermato: il magazzino è aggiornato");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/movimenti/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return formPage(model, entry);
        }
    }

    @PostMapping("/{name}/conferma")
    public String submit(@PathVariable String name, RedirectAttributes flash) {
        return act(name, flash, () -> entries.submit(name), "Movimento confermato: il magazzino è aggiornato");
    }

    @PostMapping("/{name}/annulla")
    @PreAuthorize("hasRole('OWNER')")
    public String cancel(@PathVariable String name, RedirectAttributes flash) {
        return act(name, flash, () -> entries.cancel(name), "Movimento annullato: il magazzino è tornato com'era");
    }

    @PostMapping("/{name}/elimina")
    public String delete(@PathVariable String name, RedirectAttributes flash) {
        try {
            entries.delete(name);
            flash.addFlashAttribute("ok", "Movimento " + name + " eliminato");
            return "redirect:/gestionale/movimenti";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/movimenti/" + name;
        }
    }

    private String act(String name, RedirectAttributes flash, Runnable action, String message) {
        try {
            action.run();
            flash.addFlashAttribute("ok", message);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/movimenti/" + name;
    }

    private String formPage(Model model, StockEntry entry) {
        lookups.forDocuments(model);
        model.addAttribute("doc", entry);
        return "gestionale/movimenti/modulo";
    }

    /** Dal modulo web al modulo del servizio: "articolo" può essere il codice o il codice a barre. */
    private StockEntry.Form toForm(DocumentWebForm form) {
        List<StockEntry.Row> rows = form.filledRows().stream().map(r -> {
            String typed = r.getItem() == null ? null : r.getItem().strip();
            boolean isCode = typed != null && items.find(typed).isPresent();
            return new StockEntry.Row(isCode ? typed : null, isCode ? null : typed, null, null, r.getQty(),
                    r.getUom(), r.getRate(), false, r.getBatchNo(), r.getExpiryDate(), r.getSerialNo());
        }).toList();
        return new StockEntry.Form(form.getPurpose(), form.isSetPostingTime(), form.getPostingDate(),
                form.getPostingTime(), form.getFromWarehouse(), form.getToWarehouse(), form.getRemarks(), rows);
    }

    private static DocumentWebForm fromEntry(StockEntry e) {
        DocumentWebForm f = new DocumentWebForm();
        f.setPurpose(e.purpose());
        f.setSetPostingTime(e.setPostingTime());
        f.setPostingDate(e.postingDate());
        f.setPostingTime(e.postingTime());
        f.setFromWarehouse(e.fromWarehouse());
        f.setToWarehouse(e.toWarehouse());
        f.setRemarks(e.remarks());
        for (StockEntry.Detail d : e.items()) {
            DocumentWebForm.Row row = new DocumentWebForm.Row();
            row.setItem(d.itemCode());
            row.setQty(d.qty());
            row.setUom(d.uom());
            row.setRate(d.sWarehouse() == null ? d.basicRate() : null);
            row.setBatchNo(d.batchNo());
            row.setExpiryDate(d.expiryDate());
            row.setSerialNo(d.serialNo());
            f.getRows().add(row);
        }
        return f;
    }
}
