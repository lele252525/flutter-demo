/*
 * Ispirato a ERPNext (erpnext/buying/doctype/purchase_order/purchase_order.py: validate,
 * on_submit, update_status, on_cancel; erpnext/controllers/buying_controller.py;
 * erpnext/controllers/taxes_and_totals.py). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: consegna prevista dai giorni del fornitore, stato di evasione e IVA per aliquota
 * come nell'MVP "SGA"; annullamento solo senza ricevimenti.
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Ordini ai fornitori: bozza, conferma, evasione, chiusura, annullamento. */
@Service
public class PurchaseOrderService {

    public static final String NAMING_SERIES = "PUR-ORD-.YYYY.-";

    private final PurchaseOrderRepository repository;
    private final SupplierService suppliers;
    private final ItemSupplierService itemSuppliers;
    private final ItemRepository items;
    private final WarehouseService warehouses;
    private final StockSettingsRepository stockSettings;
    private final BuyingSettings settings;
    private final OrderedQty orderedQty;
    private final NamingSeries naming;
    private final Clock clock;

    public PurchaseOrderService(PurchaseOrderRepository repository, SupplierService suppliers,
                                ItemSupplierService itemSuppliers, ItemRepository items, WarehouseService warehouses,
                                StockSettingsRepository stockSettings, BuyingSettings settings, OrderedQty orderedQty,
                                NamingSeries naming, Clock clock) {
        this.repository = repository;
        this.suppliers = suppliers;
        this.itemSuppliers = itemSuppliers;
        this.items = items;
        this.warehouses = warehouses;
        this.stockSettings = stockSettings;
        this.settings = settings;
        this.orderedQty = orderedQty;
        this.naming = naming;
        this.clock = clock;
    }

    public PurchaseOrder get(String name) {
        return repository.find(name).orElseThrow(() -> new DocumentNotFound("Ordine al fornitore", name));
    }

    public List<PurchaseOrder.Summary> list(String status, String supplier, String item, int limit) {
        return repository.list(blankToNull(status), blankToNull(supplier), blankToNull(item), LocalDate.now(clock),
                Math.min(Math.max(limit, 1), 500));
    }

    // =====================================================================
    // bozza
    // =====================================================================

    @Transactional
    public PurchaseOrder create(PurchaseOrder.Form form, String owner) {
        LocalDate date = form.transactionDate() == null ? LocalDate.now(clock) : form.transactionDate();
        String name = naming.next(NAMING_SERIES, date);
        Validated v = validate(name, form, date);
        repository.insert(v.header(owner));
        repository.replaceItems(name, v.items(), v.netTotal(), v.taxes());
        return get(name);
    }

    @Transactional
    public PurchaseOrder update(String name, PurchaseOrder.Form form) {
        PurchaseOrder current = get(name);
        requireDraft(current);
        LocalDate date = form.transactionDate() == null ? current.transactionDate() : form.transactionDate();
        if (date.getYear() != current.transactionDate().getYear()) {
            throw new ValidationError("La data deve restare nell'anno " + current.transactionDate().getYear()
                    + " della numerazione");
        }
        Validated v = validate(name, form, date);
        repository.updateHeader(v.header(current.owner()));
        repository.replaceItems(name, v.items(), v.netTotal(), v.taxes());
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        PurchaseOrder o = get(name);
        if (!o.draft()) {
            throw new ValidationError("Si elimina solo un ordine in bozza; uno confermato si annulla o si chiude");
        }
        repository.delete(name);
    }

    private record Validated(PurchaseOrder order, List<PurchaseOrder.Item> items, double netTotal, double taxes) {
        PurchaseOrder header(String owner) {
            return new PurchaseOrder(order.name(), order.supplier(), null, order.transactionDate(), order.scheduleDate(),
                    order.setWarehouse(), order.supplierReference(), order.status(), 0, 0, 0, 0, 0, 0, order.remarks(),
                    owner, null, null, null, null, List.of());
        }
    }

    private Validated validate(String name, PurchaseOrder.Form form, LocalDate date) {
        Supplier supplier = suppliers.requireActive(form.supplier());
        String setWarehouse = blankToNull(form.setWarehouse());
        if (setWarehouse == null) setWarehouse = stockSettings.get().defaultWarehouse();
        if (setWarehouse == null) {
            throw new ValidationError("Indica il magazzino in cui arriva la merce");
        }
        warehouses.validateForTransaction(setWarehouse);
        if (form.items() == null || form.items().isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        double defaultVat = settings.get().defaultVatRate();
        List<PurchaseOrder.Item> rows = new ArrayList<>();
        int idx = 0;
        LocalDate latest = null;
        for (PurchaseOrder.Row row : form.items()) {
            if (row == null || (blank(row.itemCode()) && blank(row.barcode()))) {
                continue;
            }
            idx++;
            String where = "Riga " + idx + ": ";
            String code = blankToNull(row.itemCode());
            String uom = blankToNull(row.uom());
            if (code == null) {
                var match = items.findByBarcode(row.barcode().strip())
                        .orElseThrow(() -> new ValidationError(where + "nessun articolo con il codice a barre " + row.barcode()));
                code = match.itemCode();
                if (uom == null) uom = match.uom();
            }
            String c = code;
            Item item = items.find(code).orElseThrow(() -> new ValidationError(where + "l'articolo " + c + " non esiste"));
            if (Boolean.TRUE.equals(item.disabled())) {
                throw new ValidationError(where + "l'articolo " + code + " è disattivato");
            }
            if (Boolean.TRUE.equals(item.hasVariants())) {
                throw new ValidationError(where + code + " è un modello: scegli una delle sue varianti");
            }
            if (Boolean.TRUE.equals(item.isPlanningItem())) {
                throw new ValidationError(where + code + " è un codice fittizio: serve solo alla pianificazione");
            }
            if (!Boolean.TRUE.equals(item.isStockItem())) {
                throw new ValidationError(where + code + " non si tiene a magazzino: le spese e i servizi si registrano "
                        + "direttamente sulla fattura del fornitore");
            }
            double qty = row.qty() == null ? 0 : row.qty();
            if (qty <= 0) {
                throw new ValidationError(where + "la quantità deve essere maggiore di zero");
            }
            ItemSupplierService.Quote quote = itemSuppliers.quote(code, supplier.name(), uom);
            uom = quote.uom();
            double rate = row.rate() == null ? quote.rate() : row.rate();
            if (rate < 0) {
                throw new ValidationError(where + "il prezzo non può essere negativo");
            }
            double disc = row.discountPct() == null ? 0 : row.discountPct();
            if (disc < 0 || disc > 100) {
                throw new ValidationError(where + "lo sconto va da 0 a 100 %");
            }
            double vat = row.vatRate() == null ? defaultVat : row.vatRate();
            if (vat < 0 || vat >= 100) {
                throw new ValidationError(where + "l'aliquota IVA va da 0 a 99 %");
            }
            LocalDate schedule = row.scheduleDate() != null ? row.scheduleDate()
                    : form.scheduleDate() != null ? form.scheduleDate() : date.plusDays(quote.leadTimeDays());
            if (schedule.isBefore(date)) {
                throw new ValidationError(where + "la consegna prevista non può essere prima della data dell'ordine");
            }
            String wh = blankToNull(row.warehouse()) == null ? setWarehouse : row.warehouse().strip();
            if (!wh.equals(setWarehouse)) warehouses.validateForTransaction(wh);
            double stockQty = Money.qty(qty * quote.conversionFactor());
            double amount = Money.eur(qty * rate * (1 - disc / 100));
            rows.add(new PurchaseOrder.Item(null, idx, code, item.itemName(), quote.supplierPartNo(), qty, uom,
                    item.stockUom(), quote.conversionFactor(), stockQty, Money.rate(rate), disc, amount, vat, schedule,
                    wh, 0, 0, blankToNull(row.remarks())));
            if (latest == null || schedule.isAfter(latest)) latest = schedule;
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        LocalDate schedule = form.scheduleDate() != null ? form.scheduleDate() : latest;
        if (schedule.isBefore(date)) {
            throw new ValidationError("La consegna prevista non può essere prima della data dell'ordine");
        }
        double net = Money.eur(rows.stream().mapToDouble(PurchaseOrder.Item::amount).sum());
        double taxes = taxes(rows.stream().map(r -> new double[]{r.vatRate(), r.amount()}).toList());
        PurchaseOrder header = new PurchaseOrder(name, supplier.name(), supplier.supplierName(), date, schedule,
                setWarehouse, blankToNull(form.supplierReference()), PurchaseOrder.DRAFT, 0, 0, 0, 0, 0, 0,
                blankToNull(form.remarks()), null, null, null, null, null, List.of());
        return new Validated(header, rows, net, taxes);
    }

    /** IVA per aliquota: si calcola sul totale dell'imponibile di ogni aliquota, come in fattura. */
    static double taxes(List<double[]> rateAndAmount) {
        Map<Double, Double> byRate = new TreeMap<>();
        for (double[] r : rateAndAmount) {
            byRate.merge(r[0], r[1], Double::sum);
        }
        double total = 0;
        for (var e : byRate.entrySet()) {
            total += Money.vat(Money.eur(e.getValue()), e.getKey());
        }
        return Money.eur(total);
    }

    // =====================================================================
    // conferma, chiusura, annullamento
    // =====================================================================

    /** Conferma: la merce diventa "ordinata" e la quantità prevista sale. */
    @Transactional
    public PurchaseOrder submit(String name, String user) {
        PurchaseOrder o = get(name);
        requireDraft(o);
        suppliers.requireActive(o.supplier());
        repository.submit(name, user);
        refreshBins(o);
        return get(name);
    }

    /** Chiusura: il resto non arriverà più, l'ordinato si azzera. */
    @Transactional
    public PurchaseOrder close(String name, String user) {
        PurchaseOrder o = get(name);
        if (!o.open()) {
            throw new ValidationError("Si chiude solo un ordine confermato con merce ancora da ricevere");
        }
        repository.close(name, user);
        refreshBins(o);
        return get(name);
    }

    /** Riapertura di un ordine chiuso. */
    @Transactional
    public PurchaseOrder reopen(String name) {
        PurchaseOrder o = get(name);
        if (!PurchaseOrder.CLOSED.equals(o.status())) {
            throw new ValidationError("L'ordine " + name + " non è chiuso");
        }
        repository.setStatus(name, PurchaseOrder.TO_RECEIVE);
        updateStatus(name);
        return get(name);
    }

    /** Annullamento: solo se non è ancora arrivato niente e non ci sono fatture. */
    @Transactional
    public PurchaseOrder cancel(String name) {
        PurchaseOrder o = get(name);
        if (o.draft()) {
            throw new ValidationError("L'ordine è in bozza: si può eliminare");
        }
        if (PurchaseOrder.CANCELLED.equals(o.status())) {
            throw new ValidationError("L'ordine " + name + " è già annullato");
        }
        if (repository.hasReceipts(name)) {
            throw new ValidationError("Per l'ordine " + name + " è già arrivata della merce: annulla prima i ricevimenti "
                    + "oppure chiudi l'ordine");
        }
        if (repository.hasInvoices(name)) {
            throw new ValidationError("L'ordine " + name + " è in una fattura: annulla prima la fattura");
        }
        repository.setStatus(name, PurchaseOrder.CANCELLED);
        refreshBins(o);
        return get(name);
    }

    // ---------- chiamati da ricevimenti e fatture ----------

    /** Dopo un ricevimento (o il suo annullamento): percentuali, stato e ordinato. */
    @Transactional
    public void updateStatus(String name) {
        repository.refreshPercentages(name);
        PurchaseOrder o = get(name);
        if (o.open() || PurchaseOrder.COMPLETED.equals(o.status())) {
            boolean all = o.items().stream().allMatch(i -> i.receivedQty() >= i.qty() - 1e-9);
            String status = all ? PurchaseOrder.COMPLETED : PurchaseOrder.TO_RECEIVE;
            if (!status.equals(o.status())) repository.setStatus(name, status);
        }
        refreshBins(o);
    }

    void refreshBins(PurchaseOrder o) {
        Set<OrderedQty.Key> keys = new LinkedHashSet<>();
        o.items().forEach(i -> keys.add(new OrderedQty.Key(i.itemCode(), i.warehouse())));
        orderedQty.refresh(keys);
    }

    private static void requireDraft(PurchaseOrder o) {
        if (!o.draft()) {
            throw new ValidationError("L'ordine " + o.name() + " non è più in bozza");
        }
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }
}
