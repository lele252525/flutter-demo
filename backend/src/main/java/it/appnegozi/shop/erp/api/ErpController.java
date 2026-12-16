package it.appnegozi.shop.erp.api;

import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.batch.BatchService;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
import it.appnegozi.shop.erp.stock.StockSettings;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.item.ItemService;
import it.appnegozi.shop.erp.stock.price.PriceService;
import it.appnegozi.shop.erp.stock.report.StockReports;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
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
import java.util.UUID;

/**
 * API del gestionale: anagrafiche e report. Titolari e commessi
 * (/api/manage/** in SecurityConfig); impostazioni, magazzini, listini ed
 * eliminazioni solo il titolare.
 *
 * <p>Analogia Spring MVC: un {@code @RestController} sottile; le regole
 * stanno nei servizi tradotti da ERPNext.
 */
@RestController
@RequestMapping("/api/manage/erp")
public class ErpController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final SetupService setup;
    private final WarehouseService warehouses;
    private final StockSettingsRepository settings;
    private final ItemService items;
    private final PriceService prices;
    private final StockReports reports;
    private final BatchService batches;
    private final SerialNoService serials;

    public ErpController(SetupService setup, WarehouseService warehouses, StockSettingsRepository settings,
                         ItemService items, PriceService prices, StockReports reports, BatchService batches,
                         SerialNoService serials) {
        this.setup = setup;
        this.warehouses = warehouses;
        this.settings = settings;
        this.items = items;
        this.prices = prices;
        this.reports = reports;
        this.batches = batches;
        this.serials = serials;
    }

    // ---------- Impostazioni di magazzino ----------

    @GetMapping("/settings")
    public StockSettings settings() {
        return settings.get();
    }

    @PutMapping("/settings")
    @PreAuthorize(OWNER_ONLY)
    @Transactional
    public StockSettings saveSettings(@RequestBody StockSettings body) {
        StockSettings current = settings.get();
        if (!current.valuationMethod().equals(body.valuationMethod()) && settings.hasLedgerForDefaultMethod()) {
            throw new ValidationError("Ci sono già movimenti: il metodo di valorizzazione non si può più cambiare");
        }
        if (!List.of(StockSettings.FIFO, StockSettings.MOVING_AVERAGE, StockSettings.LIFO).contains(body.valuationMethod())) {
            throw new ValidationError("Metodo di valorizzazione non valido");
        }
        if (body.defaultWarehouse() != null) warehouses.validateForTransaction(body.defaultWarehouse());
        if (body.stockUom() != null) setup.requireEnabledUom(body.stockUom());
        if (body.itemGroup() != null) setup.itemGroup(body.itemGroup());
        if (body.expiryWarningDays() != null && body.expiryWarningDays() < 0) {
            throw new ValidationError("I giorni di preavviso delle scadenze non possono essere negativi");
        }
        settings.save(body);
        return settings.get();
    }

    // ---------- Unità di misura, gruppi, marchi ----------

    @GetMapping("/uoms")
    public List<SetupService.Uom> uoms() {
        return setup.uoms();
    }

    @PostMapping("/uoms")
    @PreAuthorize(OWNER_ONLY)
    public SetupService.Uom saveUom(@RequestBody SetupService.Uom uom) {
        return setup.saveUom(uom);
    }

    @GetMapping("/item-groups")
    public List<SetupService.ItemGroup> itemGroups() {
        return setup.itemGroups();
    }

    public record ItemGroupForm(String name, String parentItemGroup, boolean isGroup) {
    }

    @PostMapping("/item-groups")
    @ResponseStatus(HttpStatus.CREATED)
    public SetupService.ItemGroup createItemGroup(@RequestBody ItemGroupForm form) {
        return setup.createItemGroup(form.name(), form.parentItemGroup(), form.isGroup());
    }

    @PutMapping("/item-groups/{name}/parent")
    @PreAuthorize(OWNER_ONLY)
    public SetupService.ItemGroup moveItemGroup(@PathVariable String name, @RequestBody Map<String, String> body) {
        return setup.moveItemGroup(name, body.get("parent_item_group"));
    }

    @DeleteMapping("/item-groups/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItemGroup(@PathVariable String name) {
        setup.deleteItemGroup(name);
    }

    @GetMapping("/brands")
    public List<SetupService.Brand> brands() {
        return setup.brands();
    }

    @PostMapping("/brands")
    public SetupService.Brand saveBrand(@RequestBody SetupService.Brand brand) {
        return setup.saveBrand(brand);
    }

    @DeleteMapping("/brands/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBrand(@PathVariable String name) {
        setup.deleteBrand(name);
    }

    // ---------- Magazzini ----------

    @GetMapping("/warehouses")
    public List<WarehouseService.Warehouse> warehouses() {
        return warehouses.list();
    }

    public record WarehouseForm(String warehouseName, String parentWarehouse, boolean isGroup, boolean disabled) {
    }

    @PostMapping("/warehouses")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseService.Warehouse createWarehouse(@RequestBody WarehouseForm form) {
        return warehouses.create(form.warehouseName(), form.parentWarehouse(), form.isGroup());
    }

    @PutMapping("/warehouses/{name}")
    @PreAuthorize(OWNER_ONLY)
    public WarehouseService.Warehouse updateWarehouse(@PathVariable String name, @RequestBody WarehouseForm form) {
        return warehouses.update(name, form.parentWarehouse(), form.isGroup(), form.disabled());
    }

    @DeleteMapping("/warehouses/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWarehouse(@PathVariable String name) {
        warehouses.delete(name);
    }

    // ---------- Articoli ----------

    /**
     * Elenco articoli. {@code filter}: ALL, BELOW_REORDER (sottoscorta), EXPIRING (lotti in
     * scadenza), TEMPLATES (modelli). {@code variants=false}: le varianti solo dentro il modello.
     */
    @GetMapping("/items")
    public List<ItemRepository.ItemRow> items(@RequestParam(required = false) String q,
                                              @RequestParam(required = false) String group,
                                              @RequestParam(defaultValue = "false") boolean all,
                                              @RequestParam(defaultValue = "ALL") ItemRepository.Filter filter,
                                              @RequestParam(defaultValue = "true") boolean variants,
                                              @RequestParam(defaultValue = "200") int limit) {
        return items.search(q, group, all, filter, variants, limit);
    }

    /**
     * Articolo con giacenze per magazzino (impegnato, ordinato, previsto, riordino), prezzi,
     * lotti con giacenza, numeri di serie presenti e, per un modello, le varianti.
     */
    public record ItemDetail(Item item, List<ItemRepository.StockRow> stock, List<PriceService.ItemPrice> prices,
                             List<BatchService.BatchStock> batches, List<SerialNoService.SerialNo> serialNos,
                             List<ItemRepository.ItemRow> variants, String templateName) {
    }

    @GetMapping("/items/{code}")
    public ItemDetail item(@PathVariable String code) {
        return detail(code);
    }

    @GetMapping("/items/barcode/{barcode}")
    public ItemDetail itemByBarcode(@PathVariable String barcode) {
        return detail(items.byBarcode(barcode).itemCode());
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemDetail createItem(@RequestBody Item form, @AuthenticationPrincipal Jwt user) {
        return detail(items.create(form, user.getSubject()).itemCode());
    }

    @PutMapping("/items/{code}")
    public ItemDetail updateItem(@PathVariable String code, @RequestBody Item form) {
        return detail(items.update(code, form).itemCode());
    }

    @PostMapping("/items/{code}/disable")
    public ItemDetail disableItem(@PathVariable String code, @RequestParam(defaultValue = "true") boolean disabled) {
        return detail(items.setDisabled(code, disabled).itemCode());
    }

    @DeleteMapping("/items/{code}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@PathVariable String code) {
        items.delete(code);
    }

    private ItemDetail detail(String code) {
        Item item = items.get(code);
        return new ItemDetail(item, items.stock(code), prices.itemPrices(code, null),
                item.batched() ? batches.stock(code, null, null, false) : List.of(),
                item.serialized() ? serials.list(code, null, "Active", null, 1000) : List.of(),
                item.template() ? items.variants(code) : List.of(),
                item.variantOf() == null ? null : items.get(item.variantOf()).itemName());
    }

    // ---------- Listini e prezzi ----------

    @GetMapping("/price-lists")
    public List<PriceService.PriceList> priceLists() {
        return prices.priceLists();
    }

    @PostMapping("/price-lists")
    @PreAuthorize(OWNER_ONLY)
    public PriceService.PriceList savePriceList(@RequestBody PriceService.PriceList list) {
        return prices.savePriceList(list);
    }

    @DeleteMapping("/price-lists/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePriceList(@PathVariable String name) {
        prices.deletePriceList(name);
    }

    @GetMapping("/item-prices")
    public List<PriceService.ItemPrice> itemPrices(@RequestParam(required = false) String item,
                                                   @RequestParam(name = "price_list", required = false) String priceList) {
        return prices.itemPrices(item, priceList);
    }

    public record ItemPriceForm(String itemCode, String priceList, String uom, double priceListRate,
                                LocalDate validFrom, LocalDate validUpto) {
    }

    @PostMapping("/item-prices")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public PriceService.ItemPrice createItemPrice(@RequestBody ItemPriceForm f) {
        return prices.saveItemPrice(null, f.itemCode(), f.priceList(), f.uom(), f.priceListRate(), f.validFrom(), f.validUpto());
    }

    @PutMapping("/item-prices/{id}")
    @PreAuthorize(OWNER_ONLY)
    public PriceService.ItemPrice updateItemPrice(@PathVariable UUID id, @RequestBody ItemPriceForm f) {
        return prices.saveItemPrice(id, f.itemCode(), f.priceList(), f.uom(), f.priceListRate(), f.validFrom(), f.validUpto());
    }

    @DeleteMapping("/item-prices/{id}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItemPrice(@PathVariable UUID id) {
        prices.deleteItemPrice(id);
    }

    // ---------- Report ----------

    @GetMapping("/reports/stock-balance")
    public List<StockReports.BalanceRow> stockBalance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String warehouse,
            @RequestParam(name = "item_group", required = false) String itemGroup,
            @RequestParam(name = "item", required = false) String item,
            @RequestParam(name = "include_zero", defaultValue = "false") boolean includeZero) {
        return reports.stockBalance(date, warehouse, itemGroup, item, includeZero);
    }

    @GetMapping("/reports/stock-ledger")
    public List<StockReports.LedgerRow> stockLedger(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String item,
            @RequestParam(required = false) String warehouse,
            @RequestParam(defaultValue = "500") int limit) {
        return reports.stockLedger(from, to, item, warehouse, limit);
    }
}
