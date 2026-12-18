package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.batch.BatchService;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.item.ItemService;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
import it.appnegozi.shop.erp.stock.variant.ItemAttributeService;
import it.appnegozi.shop.erp.stock.variant.ItemVariantService;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Articoli nel gestionale web. */
@Controller
@RequestMapping("/gestionale/articoli")
public class ItemWebController {

    private final ItemService items;
    private final PriceService prices;
    private final StockReports reports;
    private final Lookups lookups;
    private final BatchService batches;
    private final SerialNoService serials;
    private final ItemAttributeService attributes;
    private final ItemVariantService variants;
    private final StockSettingsRepository settings;
    private final java.time.Clock clock;
    private final it.appnegozi.shop.erp.manufacturing.BomService boms;
    private final it.appnegozi.shop.erp.manufacturing.BomStructure bomStructure;
    private final it.appnegozi.shop.erp.buying.ItemSupplierService itemSuppliers;
    private final it.appnegozi.shop.erp.buying.BuyingReports buying;
    private final it.appnegozi.shop.erp.buying.SupplierService suppliers;

    public ItemWebController(ItemService items, PriceService prices, StockReports reports, Lookups lookups,
                             BatchService batches, SerialNoService serials, ItemAttributeService attributes,
                             ItemVariantService variants, StockSettingsRepository settings, java.time.Clock clock,
                             it.appnegozi.shop.erp.manufacturing.BomService boms,
                             it.appnegozi.shop.erp.manufacturing.BomStructure bomStructure,
                             it.appnegozi.shop.erp.buying.ItemSupplierService itemSuppliers,
                             it.appnegozi.shop.erp.buying.BuyingReports buying,
                             it.appnegozi.shop.erp.buying.SupplierService suppliers) {
        this.itemSuppliers = itemSuppliers;
        this.buying = buying;
        this.suppliers = suppliers;
        this.boms = boms;
        this.bomStructure = bomStructure;
        this.items = items;
        this.prices = prices;
        this.reports = reports;
        this.lookups = lookups;
        this.batches = batches;
        this.serials = serials;
        this.attributes = attributes;
        this.variants = variants;
        this.settings = settings;
        this.clock = clock;
    }

    private static final Map<String, ItemRepository.Filter> FILTERS = Map.of(
            "sottoscorta", ItemRepository.Filter.BELOW_REORDER,
            "scadenza", ItemRepository.Filter.EXPIRING,
            "modelli", ItemRepository.Filter.TEMPLATES);

    @GetMapping
    public String list(@RequestParam(required = false) String q, @RequestParam(required = false) String gruppo,
                       @RequestParam(defaultValue = "false") boolean tutti,
                       @RequestParam(defaultValue = "tutti") String filtro, Model model) {
        ItemRepository.Filter filter = FILTERS.getOrDefault(filtro, ItemRepository.Filter.ALL);
        model.addAttribute("rows", items.search(q, gruppo, tutti, filter, true, 500));
        model.addAttribute("filtro", FILTERS.containsKey(filtro) ? filtro : "tutti");
        int warning = settings.get().expiryWarningDaysOrDefault();
        model.addAttribute("warningDays", warning);
        model.addAttribute("expiryLimit", LocalDate.now(clock).plusDays(warning));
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

    /** Crea le varianti del modello: ogni casella è "attributo|valore". */
    @PostMapping("/{code}/varianti")
    public String createVariants(@PathVariable String code, @RequestParam(name = "valore", required = false) List<String> chosen,
                                 Model model, RedirectAttributes flash) {
        Map<String, List<String>> values = new LinkedHashMap<>();
        for (String c : chosen == null ? List.<String>of() : chosen) {
            int bar = c.indexOf('|');
            if (bar <= 0) continue;
            values.computeIfAbsent(c.substring(0, bar), k -> new java.util.ArrayList<>()).add(c.substring(bar + 1));
        }
        try {
            var result = variants.createVariants(code, values, ((WebUser) model.getAttribute("user")).subject());
            String msg = result.created().isEmpty() ? "Nessuna variante nuova"
                    : result.created().size() == 1 ? "Creata la variante " + result.created().getFirst()
                    : "Create " + result.created().size() + " varianti";
            if (!result.existing().isEmpty()) {
                msg += " (" + result.existing().size() + " c'erano già)";
            }
            flash.addFlashAttribute("ok", msg);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/articoli/" + code + "#varianti";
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

    /** Per ogni attributo del modello i valori da spuntare (per i numerici: da, a, passo). */
    private Map<String, List<String>> variantChoices(Item template) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Item.VariantAttribute a : template.attributesOrEmpty()) {
            var attr = attributes.find(a.attribute()).orElse(null);
            if (attr == null) continue;
            List<String> values = new java.util.ArrayList<>();
            if (attr.numericValues()) {
                var from = java.math.BigDecimal.valueOf(attr.fromRange());
                var to = java.math.BigDecimal.valueOf(attr.toRange());
                var step = java.math.BigDecimal.valueOf(attr.increment());
                for (var v = from; v.compareTo(to) <= 0 && values.size() < 100; v = v.add(step)) {
                    values.add(v.stripTrailingZeros().toPlainString());
                }
            } else {
                attr.valuesOrEmpty().forEach(v -> values.add(v.attributeValue()));
            }
            result.put(attr.name(), values);
        }
        return result;
    }

    private String itemPage(Model model, Item item) {
        lookups.forItems(model);
        model.addAttribute("item", item);
        model.addAttribute("attributes", attributes.list());
        model.addAttribute("reorderTypes", Item.REORDER_TYPES);
        model.addAttribute("warningDays", settings.get().expiryWarningDaysOrDefault());
        if (item != null) {
            model.addAttribute("stock", items.stock(item.itemCode()));
            model.addAttribute("batches", item.batched() ? batches.stock(item.itemCode(), null, null, false) : List.of());
            model.addAttribute("serialNos", item.serialized()
                    ? serials.list(item.itemCode(), null, "Active", null, 1000) : List.of());
            model.addAttribute("variants", item.template() ? items.variants(item.itemCode()) : List.of());
            model.addAttribute("template", item.variantOf() == null ? null : items.get(item.variantOf()));
            model.addAttribute("variantChoices", item.template() ? variantChoices(item) : Map.of());
            model.addAttribute("prices", prices.itemPrices(item.itemCode(), null));
            model.addAttribute("priceLists", prices.priceLists());
            model.addAttribute("ledger", reports.stockLedger(null, null, item.itemCode(), null, 15));
            // produzione: distinte del prodotto, dove entra come componente, cosa resterebbe orfano
            var versions = item.template() ? List.<it.appnegozi.shop.erp.manufacturing.Bom.Summary>of()
                    : boms.versionsOf(item.itemCode());
            model.addAttribute("bomVersions", versions);
            model.addAttribute("implosion", item.template() ? List.of() : bomStructure.implosion(item.itemCode()));
            model.addAttribute("exclusive", versions.stream().anyMatch(v -> "Released".equals(v.status()))
                    ? bomStructure.deletionAnalysis(item.itemCode()).exclusive() : List.of());
            // acquisti: fornitori con le condizioni, prezzi pagati, merce in arrivo
            boolean buyable = item.stockItem() && !item.template();
            model.addAttribute("itemSupplierRows", buyable ? itemSuppliers.forItem(item.itemCode()) : List.of());
            model.addAttribute("purchasePrices", buyable ? buying.priceHistory(item.itemCode(), 10) : List.of());
            model.addAttribute("incoming", buyable ? buying.pending(null, item.itemCode(), false) : List.of());
            model.addAttribute("supplierOptions", buyable ? suppliers.list(null, false) : List.of());
        }
        return "gestionale/articoli/modulo";
    }
}
