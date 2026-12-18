package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.StockSettings;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.price.PriceService;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.function.Supplier;

/**
 * Impostazioni del gestionale. La pagina la vedono tutti (c'è il tema, vedi
 * ThemeWebController); le impostazioni del negozio solo il titolare (WebSecurityConfig).
 */
@Controller
@RequestMapping("/gestionale/impostazioni")
public class SettingsWebController {

    private final StockSettingsRepository settings;
    private final SetupService setup;
    private final WarehouseService warehouses;
    private final PriceService prices;
    private final it.appnegozi.shop.erp.stock.variant.ItemAttributeService attributes;
    private final it.appnegozi.shop.erp.manufacturing.ItemFacts itemFacts;
    private final it.appnegozi.shop.erp.buying.BuyingSettings buying;
    private final it.appnegozi.shop.erp.selling.SellingSettings selling;
    private final it.appnegozi.shop.erp.selling.CompanyService company;

    public SettingsWebController(StockSettingsRepository settings, SetupService setup, WarehouseService warehouses,
                                 PriceService prices, it.appnegozi.shop.erp.stock.variant.ItemAttributeService attributes,
                                 it.appnegozi.shop.erp.manufacturing.ItemFacts itemFacts,
                                 it.appnegozi.shop.erp.buying.BuyingSettings buying,
                                 it.appnegozi.shop.erp.selling.SellingSettings selling,
                                 it.appnegozi.shop.erp.selling.CompanyService company) {
        this.selling = selling;
        this.company = company;
        this.itemFacts = itemFacts;
        this.buying = buying;
        this.settings = settings;
        this.setup = setup;
        this.warehouses = warehouses;
        this.prices = prices;
        this.attributes = attributes;
    }

    @GetMapping
    public String page(Model model) {
        WebUser user = WebModelAdvice.current();
        if (user == null || !user.isOwner()) {
            return "gestionale/impostazioni"; // il commesso vede solo l'aspetto
        }
        model.addAttribute("settings", settings.get());
        model.addAttribute("methodLocked", settings.hasLedgerForDefaultMethod());
        model.addAttribute("warehouses", warehouses.list());
        model.addAttribute("groups", setup.itemGroups());
        model.addAttribute("brands", setup.brands());
        model.addAttribute("uoms", setup.uoms());
        model.addAttribute("priceLists", prices.priceLists());
        model.addAttribute("itemAttributes", attributes.list());
        model.addAttribute("costBases", it.appnegozi.shop.erp.manufacturing.ItemFacts.COST_BASES);
        model.addAttribute("bomCostBasis", itemFacts.costBasis());
        model.addAttribute("buying", buying.get());
        model.addAttribute("selling", selling.get());
        model.addAttribute("company", company.get());
        model.addAttribute("taxRegimes", it.appnegozi.shop.erp.selling.Company.TAX_REGIMES);
        model.addAttribute("paymentModes", it.appnegozi.shop.erp.selling.Customer.PAYMENT_MODES);
        return "gestionale/impostazioni";
    }

    @PostMapping("/magazzino")
    @Transactional
    public String saveStockSettings(@RequestParam String valuationMethod,
                                    @RequestParam(defaultValue = "false") boolean allowNegativeStock,
                                    @RequestParam String defaultWarehouse, @RequestParam String itemGroup,
                                    @RequestParam String stockUom,
                                    @RequestParam(defaultValue = "false") boolean autoBatchFefo,
                                    @RequestParam(defaultValue = "30") int expiryWarningDays, RedirectAttributes flash) {
        return run(flash, "#magazzino", "Impostazioni salvate", () -> {
            StockSettings current = settings.get();
            if (!current.valuationMethod().equals(valuationMethod) && settings.hasLedgerForDefaultMethod()) {
                throw new ValidationError("Ci sono già movimenti: il metodo di valorizzazione non si può più cambiare");
            }
            if (!List.of(StockSettings.FIFO, StockSettings.MOVING_AVERAGE, StockSettings.LIFO).contains(valuationMethod)) {
                throw new ValidationError("Metodo di valorizzazione non valido");
            }
            warehouses.validateForTransaction(defaultWarehouse);
            setup.itemGroup(itemGroup);
            setup.requireEnabledUom(stockUom);
            if (expiryWarningDays < 0) {
                throw new ValidationError("I giorni di preavviso delle scadenze non possono essere negativi");
            }
            settings.save(new StockSettings(itemGroup, stockUom, defaultWarehouse, valuationMethod, allowNegativeStock,
                    autoBatchFefo, expiryWarningDays));
            return null;
        });
    }

    @PostMapping("/produzione")
    public String saveManufacturingSettings(@RequestParam String bomCostBasis, RedirectAttributes flash) {
        return run(flash, "#produzione", "Impostazioni della produzione salvate", () -> {
            itemFacts.saveCostBasis(bomCostBasis);
            return null;
        });
    }

    @PostMapping("/acquisti")
    public String saveBuyingSettings(@RequestParam(required = false) Double overReceiptAllowance,
                                     @RequestParam(required = false) Double defaultVatRate, RedirectAttributes flash) {
        return run(flash, "#acquisti", "Impostazioni degli acquisti salvate", () -> buying.save(
                new it.appnegozi.shop.erp.buying.BuyingSettings.Values(
                        overReceiptAllowance == null ? 0 : overReceiptAllowance,
                        defaultVatRate == null ? 22 : defaultVatRate)));
    }

    @PostMapping("/vendite")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('OWNER')")
    public String saveSellingSettings(@RequestParam(required = false) String sellingPriceList,
                                      @RequestParam(required = false) String defaultPaymentMode,
                                      @RequestParam(required = false) Double overDeliveryAllowance,
                                      RedirectAttributes flash) {
        return run(flash, "#vendite", "Impostazioni delle vendite salvate", () -> selling.save(
                new it.appnegozi.shop.erp.selling.SellingSettings.Values(sellingPriceList, defaultPaymentMode,
                        overDeliveryAllowance == null ? 0 : overDeliveryAllowance, 0)));
    }

    /** Dati dell'azienda: cedente della fattura elettronica e mittente dei DDT. */
    @PostMapping("/azienda")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('OWNER')")
    public String saveCompany(@ModelAttribute it.appnegozi.shop.erp.selling.Company form, RedirectAttributes flash) {
        return run(flash, "#azienda", "Dati dell'azienda salvati", () -> company.save(form));
    }

    @PostMapping("/magazzini")
    public String addWarehouse(@RequestParam String nome, @RequestParam(required = false) String padre,
                               @RequestParam(defaultValue = "false") boolean gruppo, RedirectAttributes flash) {
        return run(flash, "#magazzini", "Magazzino " + nome.strip() + " aggiunto",
                () -> warehouses.create(nome, padre, gruppo));
    }

    @PostMapping("/magazzini/{name}/attivo")
    public String toggleWarehouse(@PathVariable String name, @RequestParam boolean attivo, RedirectAttributes flash) {
        return run(flash, "#magazzini", attivo ? "Magazzino riattivato" : "Magazzino disattivato", () -> {
            var w = warehouses.get(name);
            return warehouses.update(name, w.parentWarehouse(), w.isGroup(), !attivo);
        });
    }

    @PostMapping("/magazzini/{name}/elimina")
    public String deleteWarehouse(@PathVariable String name, RedirectAttributes flash) {
        return run(flash, "#magazzini", "Magazzino eliminato", () -> {
            warehouses.delete(name);
            return null;
        });
    }

    @PostMapping("/gruppi")
    public String addGroup(@RequestParam String nome, @RequestParam(required = false) String padre,
                           @RequestParam(defaultValue = "false") boolean gruppo, RedirectAttributes flash) {
        return run(flash, "#gruppi", "Gruppo " + nome.strip() + " aggiunto", () -> setup.createItemGroup(nome, padre, gruppo));
    }

    @PostMapping("/gruppi/{name}/elimina")
    public String deleteGroup(@PathVariable String name, RedirectAttributes flash) {
        return run(flash, "#gruppi", "Gruppo eliminato", () -> {
            setup.deleteItemGroup(name);
            return null;
        });
    }

    @PostMapping("/marchi")
    public String addBrand(@RequestParam String nome, RedirectAttributes flash) {
        return run(flash, "#marchi", "Marchio aggiunto", () -> setup.saveBrand(new SetupService.Brand(nome, null)));
    }

    @PostMapping("/marchi/{name}/elimina")
    public String deleteBrand(@PathVariable String name, RedirectAttributes flash) {
        return run(flash, "#marchi", "Marchio eliminato", () -> {
            setup.deleteBrand(name);
            return null;
        });
    }

    @PostMapping("/unita")
    public String addUom(@RequestParam String nome, @RequestParam(defaultValue = "false") boolean intera,
                         RedirectAttributes flash) {
        return run(flash, "#unita", "Unità di misura salvata", () -> setup.saveUom(new SetupService.Uom(nome, intera, true)));
    }

    @PostMapping("/unita/{name}/attiva")
    public String toggleUom(@PathVariable String name, @RequestParam boolean attiva, RedirectAttributes flash) {
        return run(flash, "#unita", attiva ? "Unità riattivata" : "Unità disattivata", () -> {
            var uom = setup.uoms().stream().filter(u -> u.name().equals(name)).findFirst().orElseThrow();
            return setup.saveUom(new SetupService.Uom(name, uom.mustBeWholeNumber(), attiva));
        });
    }

    @PostMapping("/listini")
    public String addPriceList(@RequestParam String nome, @RequestParam(defaultValue = "false") boolean vendita,
                               @RequestParam(defaultValue = "false") boolean acquisto, RedirectAttributes flash) {
        return run(flash, "#listini", "Listino salvato",
                () -> prices.savePriceList(new PriceService.PriceList(nome, "EUR", acquisto, vendita, true, false)));
    }

    @PostMapping("/listini/{name}/attivo")
    public String togglePriceList(@PathVariable String name, @RequestParam boolean attivo, RedirectAttributes flash) {
        return run(flash, "#listini", attivo ? "Listino riattivato" : "Listino disattivato", () -> {
            var l = prices.priceList(name);
            return prices.savePriceList(new PriceService.PriceList(name, l.currency(), l.buying(), l.selling(), attivo,
                    l.priceNotUomDependent()));
        });
    }

    /** Attributo delle varianti: i valori arrivano come righe "Valore = SIGLA". */
    @PostMapping("/attributi")
    public String saveAttribute(@RequestParam String nome, @RequestParam(required = false) String valori,
                                @RequestParam(defaultValue = "false") boolean numerico,
                                @RequestParam(required = false) Double da, @RequestParam(required = false) Double a,
                                @RequestParam(required = false) Double passo, RedirectAttributes flash) {
        List<it.appnegozi.shop.erp.stock.variant.ItemAttributeService.Value> values = new java.util.ArrayList<>();
        if (valori != null) {
            for (String line : valori.split("\\R")) {
                if (line.isBlank()) continue;
                int eq = line.indexOf('=');
                values.add(new it.appnegozi.shop.erp.stock.variant.ItemAttributeService.Value(
                        (eq < 0 ? line : line.substring(0, eq)).strip(), eq < 0 ? null : line.substring(eq + 1).strip()));
            }
        }
        return run(flash, "#attributi", "Attributo " + nome.strip() + " salvato", () -> attributes.save(
                new it.appnegozi.shop.erp.stock.variant.ItemAttributeService.ItemAttribute(nome, numerico, da, a, passo, values)));
    }

    @PostMapping("/attributi/{name}/elimina")
    public String deleteAttribute(@PathVariable String name, RedirectAttributes flash) {
        return run(flash, "#attributi", "Attributo eliminato", () -> {
            attributes.delete(name);
            return null;
        });
    }

    private String run(RedirectAttributes flash, String anchor, String ok, Supplier<?> action) {
        try {
            action.get();
            flash.addFlashAttribute("ok", ok);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/impostazioni" + anchor;
    }
}
