/*
 * Ispirato a ERPNext (erpnext/manufacturing/doctype/work_order/work_order.py:
 * update_reserved_qty_for_production, update_planned_qty; stock_entry.py: purpose
 * "Manufacture"). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: bozza, conferma in un solo movimento e storno come nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.manufacturing;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.entry.StockEntry;
import it.appnegozi.shop.erp.stock.entry.StockEntryService;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Ordini di produzione: impegni, conferma (prelievo + carico), storno. */
@Service
public class WorkOrderService {

    public static final String NAMING_SERIES = "MFG-WO-.YYYY.-";

    private final WorkOrderRepository repository;
    private final BomRepository boms;
    private final BomCalculator calculator;
    private final StockEntryService stockEntries;
    private final StockSettingsRepository settings;
    private final ItemRepository items;
    private final WarehouseService warehouses;
    private final ItemFacts itemFacts;
    private final NamingSeries naming;
    private final Clock clock;

    public WorkOrderService(WorkOrderRepository repository, BomRepository boms, BomCalculator calculator,
                            StockEntryService stockEntries, StockSettingsRepository settings, ItemRepository items,
                            WarehouseService warehouses, ItemFacts itemFacts, NamingSeries naming, Clock clock) {
        this.repository = repository;
        this.boms = boms;
        this.calculator = calculator;
        this.stockEntries = stockEntries;
        this.settings = settings;
        this.items = items;
        this.warehouses = warehouses;
        this.itemFacts = itemFacts;
        this.naming = naming;
        this.clock = clock;
    }

    public WorkOrder get(String name) {
        return repository.find(name).orElseThrow(() -> new DocumentNotFound("Work Order", name));
    }

    public List<WorkOrder.Summary> list(String status, String item, Integer year, int limit) {
        return repository.list(blank(status) ? null : status, blank(item) ? null : item, year,
                Math.min(Math.max(limit, 1), 500));
    }

    // =====================================================================
    // bozza
    // =====================================================================

    /**
     * Nuova bozza dalla versione rilasciata: materiali dai prelievi della distinta (con le
     * scelte del configuratore), costo standard e impegni.
     */
    @Transactional
    public WorkOrder create(WorkOrder.Form form, String owner) {
        if (blank(form.bom())) {
            throw new ValidationError("Indica la distinta da produrre");
        }
        Bom bom = boms.find(form.bom().strip()).orElseThrow(() -> new DocumentNotFound("BOM", form.bom()));
        if (!bom.released()) {
            throw new ValidationError("Si produce solo dalla versione rilasciata della distinta di " + bom.item());
        }
        ItemFacts.Fact product = itemFacts.session().fact(bom.item());
        if (product.planning()) {
            throw new ValidationError(bom.item() + " è un codice fittizio: serve alla pianificazione, non si produce");
        }
        if (!product.stockItem()) {
            throw new ValidationError(bom.item() + " non si tiene a magazzino: si produce solo dentro un altro prodotto");
        }
        double qty = qty(form.qty());
        LocalDate date = form.postingDate() == null ? LocalDate.now(clock) : form.postingDate();
        String warehouse = warehouse(form.warehouse(), bom.item());

        Configuration config = BomCalculator.forProduction(Configuration.decode(form.configuration()));
        BomCalculator.Issues issues = calculator.issues(bom, qty, config);
        double standard = calculator.standardCost(bom, config);
        boolean saveConfig = bom.configurable() || !config.isDefault();

        String name = naming.next(NAMING_SERIES, date);
        repository.insert(new WorkOrder(name, date, bom.item(), null, null, bom.name(), bom.version(), qty, warehouse,
                WorkOrder.DRAFT, standard, 0, 0, 0, null, saveConfig ? config.encode() : null,
                saveConfig ? blankToNull(issues.configuration()) : null, blankToNull(form.remarks()), null, null, null,
                null, null, owner, List.of()));
        repository.replaceItems(name, items(issues, Map.of()));
        refresh(get(name), null);
        return get(name);
    }

    private static List<WorkOrder.Item> items(BomCalculator.Issues issues, Map<UUID, WorkOrder.Item> overrides) {
        List<WorkOrder.Item> out = new ArrayList<>();
        for (BomCalculator.Issue i : issues.issues()) {
            WorkOrder.Item o = overrides.get(i.bomRow());
            out.add(new WorkOrder.Item(null, i.idx(), i.bomRow(), i.itemCode(), i.itemName(), i.stockUom(), i.qty(),
                    o == null ? i.qty() : o.consumedQty(), o == null ? null : o.remarks()));
        }
        return out;
    }

    /**
     * Modifica della bozza. Cambiando la quantità i materiali si ricalcolano dalla stessa
     * versione e configurazione; le quantità effettive cambiate a mano restano come scritte.
     */
    @Transactional
    public WorkOrder update(String name, WorkOrder.Update form) {
        WorkOrder wo = get(name);
        requireDraft(wo);
        double qty = qty(form.qty());
        LocalDate date = form.postingDate() == null ? wo.postingDate() : form.postingDate();
        if (date.getYear() != wo.postingDate().getYear()) {
            throw new ValidationError("La data deve restare nell'anno " + wo.postingDate().getYear() + " della numerazione");
        }
        String warehouse = warehouse(form.warehouse(), wo.productionItem());
        Map<UUID, WorkOrder.Item> byId = new HashMap<>();
        wo.items().forEach(i -> byId.put(i.name(), i));
        Map<UUID, WorkOrder.Item> edited = new HashMap<>();
        if (form.items() != null) {
            for (WorkOrder.ItemUpdate u : form.items()) {
                WorkOrder.Item current = byId.get(u.name());
                if (current == null) {
                    throw new ValidationError("La riga " + u.name() + " non è di questo ordine");
                }
                double consumed = u.consumedQty() == null ? current.consumedQty() : u.consumedQty();
                if (consumed < 0) {
                    throw new ValidationError(current.itemCode() + ": la quantità effettiva non può essere negativa");
                }
                edited.put(u.name(), new WorkOrder.Item(current.name(), current.idx(), current.bomItem(),
                        current.itemCode(), current.itemName(), current.stockUom(), current.requiredQty(),
                        Calc.qty(consumed), blankToNull(u.remarks())));
            }
        }
        repository.updateDraft(name, date, qty, warehouse, blankToNull(form.remarks()));
        if (qty != wo.qty()) {
            Bom bom = boms.find(wo.bom()).orElseThrow();
            Map<UUID, WorkOrder.Item> overrides = new HashMap<>();
            for (WorkOrder.Item i : wo.items()) {
                WorkOrder.Item e = edited.getOrDefault(i.name(), i);
                boolean changed = e.consumedQty() != i.requiredQty() || e.remarks() != null;
                if (changed && e.bomItem() != null) overrides.put(e.bomItem(), e);
            }
            BomCalculator.Issues issues = calculator.issues(bom, qty, Configuration.decode(wo.configuration()));
            repository.replaceItems(name, items(issues, overrides));
        } else {
            edited.values().forEach(e -> repository.updateItem(e.name(), e.consumedQty(), e.remarks()));
        }
        refresh(get(name), wo);
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        WorkOrder wo = get(name);
        if (!wo.draft()) {
            throw new ValidationError("Si elimina solo un ordine in bozza: questo va stornato");
        }
        repository.delete(name);
        refresh(null, wo);
    }

    // =====================================================================
    // conferma e storno
    // =====================================================================

    /**
     * Conferma: un movimento di produzione preleva le quantità effettive e carica il prodotto
     * finito al costo dei materiali più le lavorazioni proprie (fasi della distinta e dei
     * fantasmi; i semilavorati a magazzino hanno già le loro nel costo). Gli impegni si liberano.
     */
    @Transactional
    public WorkOrder confirm(String name, String user) {
        WorkOrder wo = get(name);
        requireDraft(wo);
        Bom bom = boms.find(wo.bom()).orElseThrow();
        List<StockEntry.Row> rows = new ArrayList<>();
        for (WorkOrder.Item i : wo.items()) {
            if (i.consumedQty() > 0) {
                rows.add(new StockEntry.Row(i.itemCode(), null, wo.warehouse(), null, i.consumedQty(), i.stockUom(),
                        null, false));
            }
        }
        rows.add(new StockEntry.Row(wo.productionItem(), null, null, wo.warehouse(), wo.qty(), wo.stockUom(),
                wo.standardCost(), true));
        double labour = calculator.ownLabourCost(bom, wo.qty(), Configuration.decode(wo.configuration()));
        boolean today = wo.postingDate().equals(LocalDate.now(clock));
        StockEntry.Form form = new StockEntry.Form(StockEntry.MANUFACTURE, !today, wo.postingDate(),
                today ? null : LocalTime.NOON, null, null,
                "Produzione " + wo.name() + " " + wo.productionItem() + " (distinta v" + wo.bomVersion() + ")"
                        + (wo.remarks() == null ? "" : ": " + wo.remarks()),
                rows);
        StockEntry entry = stockEntries.createManufacture(form, wo.name(), labour, user);
        double material = Calc.money(entry.totalOutgoingValue());
        double unit = Calc.qty((material + labour) / wo.qty());
        repository.complete(name, entry.name(), material, labour, unit, user);
        refresh(get(name), null);
        return get(name);
    }

    /** Storno: si annulla il movimento di produzione (il prodotto deve essere ancora in magazzino). */
    @Transactional
    public WorkOrder reverse(String name, String reason, String user) {
        WorkOrder wo = get(name);
        if (wo.draft()) {
            throw new ValidationError("L'ordine " + name + " è in bozza: non c'è niente da stornare, si può eliminare");
        }
        if (WorkOrder.REVERSED.equals(wo.status())) {
            throw new ValidationError("L'ordine " + name + " è già stornato");
        }
        if (blank(reason)) {
            throw new ValidationError("Indica il motivo dello storno");
        }
        if (reason.strip().length() > 500) {
            throw new ValidationError("Il motivo dello storno è troppo lungo (al massimo 500 caratteri)");
        }
        stockEntries.cancelManufacture(wo.stockEntry());
        repository.reverse(name, reason.strip(), user);
        return get(name);
    }

    /** Produzione veloce: ordine creato e confermato insieme. */
    @Transactional
    public WorkOrder produce(WorkOrder.Form form, String user) {
        return confirm(create(form, user).name(), user);
    }

    // ---------- comuni ----------

    /** Ricalcola impegni e pianificato per gli articoli/magazzini dell'ordine (prima e dopo). */
    private void refresh(WorkOrder now, WorkOrder before) {
        Set<String> keys = new LinkedHashSet<>();
        for (WorkOrder wo : new WorkOrder[]{now, before}) {
            if (wo == null) continue;
            keys.add(wo.productionItem() + "\u0000" + wo.warehouse());
            wo.items().forEach(i -> keys.add(i.itemCode() + "\u0000" + wo.warehouse()));
        }
        repository.refreshBins(keys.stream().map(k -> k.split("\u0000")).toList());
    }

    private String warehouse(String requested, String item) {
        String wh = blankToNull(requested);
        if (wh == null) {
            wh = items.find(item).map(i -> i.defaultWarehouse()).orElse(null);
        }
        if (wh == null) {
            wh = settings.get().defaultWarehouse();
        }
        if (wh == null) {
            throw new ValidationError("Indica il magazzino della produzione");
        }
        warehouses.validateForTransaction(wh);
        return wh;
    }

    private static double qty(Double q) {
        if (q == null || q <= 0) {
            throw new ValidationError("La quantità da produrre deve essere maggiore di zero");
        }
        return q;
    }

    private static void requireDraft(WorkOrder wo) {
        if (!wo.draft()) {
            throw new ValidationError("L'ordine " + wo.name() + " non è più in bozza");
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }
}
