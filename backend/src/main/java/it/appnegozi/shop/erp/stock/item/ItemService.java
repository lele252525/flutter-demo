/*
 * Tradotto da ERPNext (erpnext/stock/doctype/item/item.py: validate, validate_uom,
 * validate_uom_conversion_factor, update_uoms / fill uoms, validate_barcode, cant_change,
 * validate_stock_uom_change, after_insert, add_price, set_opening_stock, on_trash).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; nome = codice articolo (niente naming series per gli
 * articoli); niente tasse. Varianti, lotti, seriali e riordino da item.py: validate_has_variants,
 * validate_variant_attributes, validate_stock_exists_for_template_item, validate_reorder_level,
 * validate_warehouse_for_reorder, check_if_linked_doc_exists (has_batch_no/has_serial_no),
 * update_variants.
 */
package it.appnegozi.shop.erp.stock.item;

import it.appnegozi.shop.erp.stock.variant.ItemAttributeService;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.StockSettings;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.price.PriceService;
import it.appnegozi.shop.erp.stock.reconciliation.StockReconciliationService;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Anagrafica articoli. */
@Service
public class ItemService {

    private final ItemRepository repository;
    private final SetupService setup;
    private final WarehouseService warehouses;
    private final StockSettingsRepository settings;
    private final PriceService prices;
    private final StockReconciliationService reconciliations;
    private final ItemAttributeService attributes;
    private final Clock clock;

    public ItemService(ItemRepository repository, SetupService setup, WarehouseService warehouses,
                       StockSettingsRepository settings, PriceService prices,
                       StockReconciliationService reconciliations, ItemAttributeService attributes, Clock clock) {
        this.repository = repository;
        this.setup = setup;
        this.warehouses = warehouses;
        this.settings = settings;
        this.prices = prices;
        this.reconciliations = reconciliations;
        this.attributes = attributes;
        this.clock = clock;
    }

    public Item get(String itemCode) {
        return repository.find(itemCode).orElseThrow(() -> new DocumentNotFound("Articolo", itemCode));
    }

    public List<ItemRepository.ItemRow> search(String text, String itemGroup, boolean includeDisabled, int limit) {
        return repository.search(text, itemGroup, includeDisabled, Math.min(Math.max(limit, 1), 500));
    }

    /** Elenco con filtro (sottoscorta, in scadenza entro {@code expiryWarningDays}, modelli). */
    public List<ItemRepository.ItemRow> search(String text, String itemGroup, boolean includeDisabled,
                                               ItemRepository.Filter filter, boolean withVariants, int limit) {
        int days = settings.get().expiryWarningDaysOrDefault();
        return repository.search(text, itemGroup, includeDisabled, filter, withVariants,
                LocalDate.now(clock).plusDays(days), Math.min(Math.max(limit, 1), 500));
    }

    public List<ItemRepository.ItemRow> variants(String template) {
        return repository.variants(template);
    }

    public List<ItemRepository.StockRow> stock(String itemCode) {
        return repository.stock(itemCode);
    }

    /** Articolo dal codice a barre (scanner): l'articolo e l'unità della confezione. */
    public ItemRepository.BarcodeMatch byBarcode(String barcode) {
        return repository.findByBarcode(barcode.strip())
                .orElseThrow(() -> new DocumentNotFound("Codice a barre", barcode));
    }

    @Transactional
    public Item create(Item form, String owner) {
        if (form.itemCode() == null || form.itemCode().isBlank()) {
            throw new ValidationError("Il codice articolo è obbligatorio");
        }
        String code = form.itemCode().strip();
        if (code.length() > 140) {
            throw new ValidationError("Il codice articolo è troppo lungo (massimo 140 caratteri)");
        }
        if (repository.find(code).isPresent()) {
            throw new ValidationError("Esiste già un articolo con codice " + code);
        }
        Item item = validate(code, form, null);
        repository.insert(item);
        afterInsert(item, form, owner);
        return get(code);
    }

    @Transactional
    public Item update(String itemCode, Item form) {
        Item current = get(itemCode);
        Item item = validate(itemCode, form, current);
        cantChange(current, item);
        // validate_uom: non si toglie un'unità usata dai prezzi
        Set<String> uoms = new HashSet<>();
        item.uoms().forEach(u -> uoms.add(u.uom()));
        for (String used : repository.uomsUsedByPrices(itemCode)) {
            if (!uoms.contains(used)) {
                throw new ValidationError("L'unità " + used + " è usata nei prezzi dell'articolo: non si può togliere");
            }
        }
        repository.update(item);
        if (item.template()) {
            repository.copyTemplateToVariants(item);
        }
        return get(itemCode);
    }

    @Transactional
    public Item setDisabled(String itemCode, boolean disabled) {
        Item current = get(itemCode);
        return update(itemCode, current.withDisabled(disabled));
    }

    /** {@code on_trash}: si elimina solo un articolo mai usato nei documenti. */
    @Transactional
    public void delete(String itemCode) {
        get(itemCode);
        if (repository.isUsedInDocuments(itemCode)) {
            throw new ValidationError("L'articolo " + itemCode + " è usato in alcuni documenti: si può solo disattivare");
        }
        if (repository.hasVariants(itemCode)) {
            throw new ValidationError("Il modello " + itemCode + " ha delle varianti: elimina prima quelle");
        }
        repository.delete(itemCode);
    }

    // =====================================================================
    // validate
    // =====================================================================

    private Item validate(String code, Item form, Item current) {
        StockSettings defaults = settings.get();

        String itemName = blank(form.itemName()) ? code : form.itemName().strip();
        String itemGroup = blank(form.itemGroup()) ? defaults.itemGroup() : form.itemGroup().strip();
        if (itemGroup == null) {
            throw new ValidationError("Il gruppo articolo è obbligatorio");
        }
        setup.itemGroup(itemGroup); // deve esistere
        String stockUom = blank(form.stockUom()) ? defaults.stockUom() : form.stockUom().strip();
        if (stockUom == null) {
            throw new ValidationError("L'unità di misura di magazzino è obbligatoria");
        }
        setup.requireEnabledUom(stockUom);
        String brand = blank(form.brand()) ? null : form.brand().strip();
        if (brand != null && setup.brands().stream().noneMatch(b -> b.name().equals(brand))) {
            throw new ValidationError("Il marchio " + brand + " non esiste");
        }
        String method = blank(form.valuationMethod()) ? null : form.valuationMethod();
        if (method != null && !List.of(StockSettings.FIFO, StockSettings.MOVING_AVERAGE, StockSettings.LIFO).contains(method)) {
            throw new ValidationError("Metodo di valorizzazione non valido: " + method);
        }
        String defaultWarehouse = blank(form.defaultWarehouse()) ? null : form.defaultWarehouse().strip();
        if (defaultWarehouse != null) {
            warehouses.validateForTransaction(defaultWarehouse);
        }
        if (form.valuationRate() != null && form.valuationRate() < 0) {
            throw new ValidationError("Il costo non può essere negativo");
        }
        if (form.standardRate() != null && form.standardRate() < 0) {
            throw new ValidationError("Il prezzo di vendita non può essere negativo");
        }

        List<Item.UomConversion> uoms = validateUoms(form.uoms(), stockUom, current);
        List<Item.Barcode> barcodes = validateBarcodes(code, form.barcodes(), uoms);

        // ---- lotti e numeri di serie ----
        boolean batch = form.batched();
        boolean serial = form.serialized();
        boolean expiry = Boolean.TRUE.equals(form.hasExpiryDate());
        boolean newBatch = Boolean.TRUE.equals(form.createNewBatch());
        if ((batch || serial) && !form.stockItem()) {
            throw new ValidationError("Lotti e numeri di serie valgono solo per gli articoli di magazzino");
        }
        if (expiry && !batch) {
            throw new ValidationError("La scadenza si gestisce con i lotti: attiva anche la gestione a lotti");
        }
        if (newBatch && !batch) {
            throw new ValidationError("Il lotto automatico richiede la gestione a lotti");
        }
        Integer shelfLife = expiry ? form.shelfLifeInDays() : null;
        if (shelfLife != null && shelfLife <= 0) {
            throw new ValidationError("La durata del prodotto deve essere di almeno un giorno");
        }
        if (serial && setup.requireEnabledUom(stockUom).mustBeWholeNumber() == false) {
            throw new ValidationError("Un articolo con numeri di serie si conta a pezzi: scegli un'unità senza decimali");
        }

        // ---- codice fittizio: serve solo alla pianificazione ----
        boolean planning = form.planning();
        if (planning && (form.stockItem() || batch || serial)) {
            throw new ValidationError("Un codice fittizio non si tiene a magazzino: togli la spunta \"si tiene a magazzino\"");
        }

        // ---- varianti (validate_has_variants, validate_variant_attributes) ----
        boolean template = form.template();
        if (planning && (template || !blank(form.variantOf()))) {
            throw new ValidationError("Un codice fittizio non può essere un modello o una variante");
        }
        String variantOf = blank(form.variantOf()) ? null : form.variantOf().strip();
        List<Item.VariantAttribute> attrs = new ArrayList<>();
        if (template && variantOf != null) {
            throw new ValidationError("Un modello non può essere a sua volta una variante");
        }
        if (template) {
            Set<String> seen = new HashSet<>();
            for (Item.VariantAttribute a : form.attributesOrEmpty()) {
                if (a == null || blank(a.attribute())) continue;
                String name = attributes.get(a.attribute().strip()).name();
                if (!seen.add(name)) {
                    throw new ValidationError("L'attributo " + name + " compare più volte");
                }
                attrs.add(new Item.VariantAttribute(name, null));
            }
            if (attrs.isEmpty()) {
                throw new ValidationError("Un modello con varianti ha bisogno di almeno un attributo (es. Taglia)");
            }
            if (!barcodes.isEmpty()) {
                throw new ValidationError("I codici a barre si mettono sulle varianti, non sul modello");
            }
            if (form.openingStock() != null && form.openingStock() > 0) {
                throw new ValidationError("Il modello non ha giacenza: si caricano le varianti");
            }
        } else if (variantOf != null) {
            Item parent = repository.find(variantOf)
                    .orElseThrow(() -> new ValidationError("Il modello " + variantOf + " non esiste"));
            if (!parent.template()) {
                throw new ValidationError(variantOf + " non è un modello con varianti");
            }
            for (Item.VariantAttribute ta : parent.attributesOrEmpty()) {
                String value = form.attributesOrEmpty().stream()
                        .filter(a -> a != null && ta.attribute().equals(a.attribute())).map(Item.VariantAttribute::attributeValue)
                        .findFirst().orElse(null);
                attrs.add(new Item.VariantAttribute(ta.attribute(), attributes.validateValue(ta.attribute(), value)));
            }
            repository.variantWith(variantOf, attrs, code).ifPresent(other -> {
                throw new ValidationError("Esiste già la variante " + other + " con gli stessi valori");
            });
        }

        // ---- scorte e riordino (validate_reorder_level, validate_warehouse_for_reorder) ----
        double safety = form.safetyStock() == null ? 0 : form.safetyStock();
        int leadTime = form.leadTimeDays() == null ? 0 : form.leadTimeDays();
        double minOrder = form.minOrderQty() == null ? 0 : form.minOrderQty();
        if (safety < 0 || minOrder < 0 || leadTime < 0) {
            throw new ValidationError("Scorta di sicurezza, tempo di riordino e quantità minima non possono essere negativi");
        }
        List<Item.Reorder> reorder = new ArrayList<>();
        Set<String> reorderWarehouses = new HashSet<>();
        for (Item.Reorder r : form.reorderOrEmpty()) {
            if (r == null || blank(r.warehouse())) continue;
            String wh = r.warehouse().strip();
            if (!reorderWarehouses.add(wh)) {
                throw new ValidationError("Il magazzino " + wh + " compare più volte nei livelli di riordino");
            }
            warehouses.validateForTransaction(wh);
            if (r.warehouseReorderLevel() < 0 || r.warehouseReorderQty() < 0) {
                throw new ValidationError("Livello e quantità di riordino non possono essere negativi");
            }
            String type = blank(r.materialRequestType()) ? "Purchase" : r.materialRequestType();
            if (!Item.REORDER_TYPES.contains(type)) {
                throw new ValidationError("Tipo di riordino non valido: " + type);
            }
            reorder.add(new Item.Reorder(wh, r.warehouseReorderLevel(), r.warehouseReorderQty(), type));
        }

        return new Item(code, itemName, itemGroup, stockUom, brand, blank(form.description()) ? null : form.description(),
                blank(form.image()) ? null : form.image(), form.stockItem(), Boolean.TRUE.equals(form.disabled()),
                method, form.valuationRate() == null ? 0.0 : form.valuationRate(),
                form.standardRate() == null ? 0.0 : form.standardRate(), Boolean.TRUE.equals(form.allowNegativeStock()),
                defaultWarehouse, barcodes, uoms, form.openingStock(),
                batch, batch && newBatch, batch ? blankToNull(form.batchNumberSeries()) : null, expiry, shelfLife,
                serial, serial ? blankToNull(form.serialNoSeries()) : null,
                template, variantOf, attrs, safety, leadTime, minOrder, reorder, planning);
    }

    /**
     * {@code validate_uom} + {@code update_uoms}: l'unità di magazzino è sempre presente con
     * fattore 1; se cambia l'unità di magazzino la tabella riparte da zero.
     */
    private List<Item.UomConversion> validateUoms(List<Item.UomConversion> input, String stockUom, Item current) {
        List<Item.UomConversion> rows = input == null ? List.of() : input;
        if (current != null && !Objects.equals(current.stockUom(), stockUom)) {
            rows = List.of(); // stock_uom cambiato: si svuota (item.py: update_uoms)
        }
        List<Item.UomConversion> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        result.add(new Item.UomConversion(stockUom, 1));
        seen.add(stockUom);
        for (Item.UomConversion row : rows) {
            if (row == null || blank(row.uom())) continue;
            String uom = row.uom().strip();
            if (uom.equals(stockUom)) {
                if (row.conversionFactor() != 1) {
                    throw new ValidationError("Il fattore di conversione dell'unità di magazzino deve essere 1");
                }
                continue;
            }
            if (!seen.add(uom)) {
                throw new ValidationError("L'unità " + uom + " compare più volte nelle conversioni");
            }
            setup.requireEnabledUom(uom);
            if (row.conversionFactor() <= 0) {
                throw new ValidationError("Il fattore di conversione di " + uom + " deve essere maggiore di zero");
            }
            result.add(new Item.UomConversion(uom, row.conversionFactor()));
        }
        return result;
    }

    /** {@code validate_barcode}: unici in tutto il negozio e, se c'è il tipo, con la cifra di controllo giusta. */
    private List<Item.Barcode> validateBarcodes(String code, List<Item.Barcode> input, List<Item.UomConversion> uoms) {
        List<Item.Barcode> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (input == null) return result;
        for (Item.Barcode row : input) {
            if (row == null || blank(row.barcode())) continue;
            String barcode = row.barcode().strip();
            if (!seen.add(barcode)) {
                throw new ValidationError("Il codice a barre " + barcode + " compare più volte");
            }
            repository.barcodeOwner(barcode, code).ifPresent(other -> {
                throw new ValidationError("Il codice a barre " + barcode + " è già usato dall'articolo " + other);
            });
            String type = blank(row.barcodeType()) || !BarcodeCheck.TYPES.contains(row.barcodeType()) ? null : row.barcodeType();
            if (type != null && !BarcodeCheck.isValid(type, barcode)) {
                throw new ValidationError("Il codice a barre " + barcode + " non è un codice " + type + " valido");
            }
            String uom = blank(row.uom()) ? null : row.uom().strip();
            if (uom != null && uoms.stream().noneMatch(u -> u.uom().equals(uom))) {
                throw new ValidationError("L'unità " + uom + " del codice a barre " + barcode + " non è tra quelle dell'articolo");
            }
            result.add(new Item.Barcode(barcode, type, uom));
        }
        return result;
    }

    /**
     * {@code cant_change} + {@code validate_stock_uom_change}: con movimenti già registrati non si
     * cambiano articolo di magazzino, unità di magazzino e metodo di valorizzazione
     * (si può solo passare alla media mobile).
     */
    private void cantChange(Item current, Item updated) {
        // un modello con varianti resta modello, con gli stessi attributi (validate_has_variants)
        if (current.template() && repository.hasVariants(current.itemCode())) {
            if (!updated.template()) {
                throw new ValidationError("Il modello " + current.itemCode() + " ha delle varianti: non si può trasformare"
                        + " in un articolo normale");
            }
            if (!Objects.equals(current.attributesOrEmpty(), updated.attributesOrEmpty())) {
                throw new ValidationError("Il modello " + current.itemCode() + " ha delle varianti: gli attributi non"
                        + " si cambiano");
            }
        }
        if (!repository.hasLedgerEntries(current.itemCode())) {
            return;
        }
        List<String> changed = new ArrayList<>();
        if (current.stockItem() != updated.stockItem()) changed.add("articolo di magazzino");
        if (current.batched() != updated.batched()) changed.add("gestione a lotti");
        if (current.serialized() != updated.serialized()) changed.add("numeri di serie");
        if (current.template() != updated.template()) changed.add("modello con varianti");
        if (!Objects.equals(current.variantOf(), updated.variantOf())) changed.add("modello della variante");
        if (!Objects.equals(current.attributesOrEmpty(), updated.attributesOrEmpty())) changed.add("valori degli attributi");
        if (!Objects.equals(current.stockUom(), updated.stockUom())) changed.add("unità di magazzino");
        if (!Objects.equals(current.valuationMethod(), updated.valuationMethod())
                && !StockSettings.MOVING_AVERAGE.equals(updated.valuationMethod())) {
            changed.add("metodo di valorizzazione");
        }
        if (!changed.isEmpty()) {
            throw new ValidationError("L'articolo " + current.itemCode() + " ha già movimenti: non si può cambiare "
                    + String.join(", ", changed));
        }
    }

    /** {@code after_insert}: prezzo di vendita nel listino e giacenza iniziale. */
    private void afterInsert(Item item, Item form, String owner) {
        if (item.standardRate() != null && item.standardRate() > 0) {
            prices.defaultSellingPriceList().ifPresent(list ->
                    prices.saveItemPrice(null, item.itemCode(), list, item.stockUom(), item.standardRate(),
                            LocalDate.now(clock), null));
        }
        if (form.openingStock() != null && form.openingStock() > 0 && item.stockItem()) {
            if (item.serialized()) {
                throw new ValidationError("Per un articolo con numeri di serie la giacenza iniziale si fa con un carico,"
                        + " indicando i numeri dei pezzi");
            }
            if (item.batched() && !Boolean.TRUE.equals(item.createNewBatch())) {
                throw new ValidationError("Per un articolo a lotti la giacenza iniziale si fa con un carico,"
                        + " indicando il lotto (oppure attiva il lotto automatico)");
            }
            if (item.valuationRate() == null || item.valuationRate() <= 0) {
                throw new ValidationError("Per la giacenza iniziale indica anche il costo dell'articolo");
            }
            String warehouse = item.defaultWarehouse() != null ? item.defaultWarehouse() : settings.get().defaultWarehouse();
            if (warehouse == null) {
                throw new ValidationError("Per la giacenza iniziale serve un magazzino predefinito");
            }
            reconciliations.createOpeningStock(item.itemCode(), warehouse, form.openingStock(), item.valuationRate(), owner);
        }
    }


    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return blank(value) ? null : value.strip();
    }
}
