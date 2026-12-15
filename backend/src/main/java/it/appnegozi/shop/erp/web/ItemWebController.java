package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemService;
import it.appnegozi.shop.erp.stock.price.PriceService;
import it.appnegozi.shop.erp.stock.report.StockReports;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.UUID;

/** Articoli nel gestionale web. */
@Controller
@RequestMapping("/gestionale/articoli")
public class ItemWebController {

    private final ItemService items;
    private final PriceService prices;
    private final StockReports reports;
    private final Lookups lookups;

    public ItemWebController(ItemService items, PriceService prices, StockReports reports, Lookups lookups) {
        this.items = items;
        this.prices = prices;
        this.reports = reports;
        this.lookups = lookups;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String q, @RequestParam(required = false) String gruppo,
                       @RequestParam(defaultValue = "false") boolean tutti, Model model) {
        model.addAttribute("rows", items.search(q, gruppo, tutti, 500));
        model.addAttribute("q", q);
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("tutti", tutti);
        lookups.forItems(model);
        return "gestionale/articoli/elenco";
    }

    @GetMapping("/nuovo")
    public String newItem(Model model) {
        model.addAttribute("form", new ItemWebForm().withBlankRows());
        return itemPage(model, null);
    }

    @PostMapping("/nuovo")
    public String create(@ModelAttribute("form") ItemWebForm form, Model model, RedirectAttributes flash) {
        try {
            Item item = items.create(form.toItem(false), ((WebUser) model.getAttribute("user")).subject());
            flash.addFlashAttribute("ok", "Articolo " + item.itemCode() + " creato");
            return "redirect:/gestionale/articoli/" + item.itemCode();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows();
            return itemPage(model, null);
        }
    }

    @GetMapping("/{code}")
    public String edit(@PathVariable String code, Model model) {
        Item item = items.get(code);
        model.addAttribute("form", ItemWebForm.of(item).withBlankRows());
        return itemPage(model, item);
    }

    @PostMapping("/{code}")
    public String update(@PathVariable String code, @ModelAttribute("form") ItemWebForm form, Model model,
                         RedirectAttributes flash) {
        Item current = items.get(code);
        form.setItemCode(code);
        try {
            items.update(code, form.toItem(current.disabled()));
            flash.addFlashAttribute("ok", "Modifiche salvate");
            return "redirect:/gestionale/articoli/" + code;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows();
            return itemPage(model, current);
        }
    }

    @PostMapping("/{code}/attivo")
    public String setActive(@PathVariable String code, @RequestParam boolean attivo, RedirectAttributes flash) {
        items.setDisabled(code, !attivo);
        flash.addFlashAttribute("ok", attivo ? "Articolo riattivato" : "Articolo disattivato: non compare più nei documenti");
        return "redirect:/gestionale/articoli/" + code;
    }

    @PostMapping("/{code}/elimina")
    @PreAuthorize("hasRole('OWNER')")
    public String delete(@PathVariable String code, RedirectAttributes flash) {
        try {
            items.delete(code);
            flash.addFlashAttribute("ok", "Articolo " + code + " eliminato");
            return "redirect:/gestionale/articoli";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/articoli/" + code;
        }
    }

    @PostMapping("/{code}/prezzi")
    @PreAuthorize("hasRole('OWNER')")
    public String addPrice(@PathVariable String code, @RequestParam String listino, @RequestParam(required = false) String unita,
                           @RequestParam double prezzo,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dal,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate al,
                           RedirectAttributes flash) {
        try {
            prices.saveItemPrice(null, code, listino, unita, prezzo, dal, al);
            flash.addFlashAttribute("ok", "Prezzo aggiunto al listino " + listino);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/articoli/" + code + "#prezzi";
    }

    @PostMapping("/{code}/prezzi/{id}/elimina")
    @PreAuthorize("hasRole('OWNER')")
    public String deletePrice(@PathVariable String code, @PathVariable UUID id, RedirectAttributes flash) {
        prices.deleteItemPrice(id);
        flash.addFlashAttribute("ok", "Prezzo eliminato");
        return "redirect:/gestionale/articoli/" + code + "#prezzi";
    }

    private String itemPage(Model model, Item item) {
        lookups.forItems(model);
        model.addAttribute("item", item);
        if (item != null) {
            model.addAttribute("stock", reports.stockBalance(null, null, null, item.itemCode(), false));
            model.addAttribute("prices", prices.itemPrices(item.itemCode(), null));
            model.addAttribute("priceLists", prices.priceLists());
            model.addAttribute("ledger", reports.stockLedger(null, null, item.itemCode(), null, 15));
        }
        return "gestionale/articoli/modulo";
    }
}
