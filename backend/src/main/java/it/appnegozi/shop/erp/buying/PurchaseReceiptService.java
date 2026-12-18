/*
 * Ispirato a ERPNext (erpnext/stock/doctype/purchase_receipt/purchase_receipt.py: validate,
 * on_submit, on_cancel, update_prevdoc_status; erpnext/controllers/status_updater.py:
 * limits_crossed_error con over_delivery_receipt_allowance; erpnext/controllers/sales_and_purchase_return.py:
 * validate_returned_items, make_return_doc; erpnext/buying/utils.py: update_last_purchase_rate).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: il movimento di magazzino è un carico collegato (scarico per i resi), così lotti,
 * numeri di serie e costi seguono le stesse regole dei carichi.
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.entry.StockEntry;
import it.appnegozi.shop.erp.stock.entry.StockEntryService;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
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

/** Ricevimenti merce e resi al fornitore. */
@Service
public class PurchaseReceiptService {

    public static final String NAMING_SERIES = "MAT-PRE-.YYYY.-";
    public static final String RETURN_SERIES = "MAT-PRE-RET-.YYYY.-";

    private final PurchaseReceiptRepository repository;
    private final PurchaseOrderRepository orders;
    private final PurchaseOrderService orderService;
    private final SupplierService suppliers;
    private final ItemSupplierService itemSuppliers;
    private final ItemRepository items;
    private final WarehouseService warehouses;
    private final StockSettingsRepository stockSettings;
    private final BuyingSettings settings;
    private final StockEntryService stockEntries;
    private final NamingSeries naming;
    private final Clock clock;

    public PurchaseReceiptService(PurchaseReceiptRepository repository, PurchaseOrderRepository orders,
                                  PurchaseOrderService orderService, SupplierService suppliers,
                                  ItemSupplierService itemSuppliers, ItemRepository items, WarehouseService warehouses,
                                  StockSettingsRepository stockSettings, BuyingSettings settings,
                                  StockEntryService stockEntries, NamingSeries naming, Clock clock) {
        this.repository = repository;
        this.orders = orders;
        this.orderService = orderService;
        this.suppliers = suppliers;
        this.itemSuppliers = itemSuppliers;
        this.items = items;
        this.warehouses = warehouses;
        this.stockSettings = stockSettings;
        this.settings = settings;
        this.stockEntries = stockEntries;
        this.naming = naming;
        this.clock = clock;
    }

    public PurchaseReceipt get(String name) {
        return repository.find(name).orElseThrow(() -> new DocumentNotFound("Ricevimento merce", name));
    }

    public List<PurchaseReceipt.Summary> list(String status, String supplier, String order, Boolean returns, int limit) {
        return repository.list(blankToNull(status), blankToNull(supplier), blankToNull(order), returns,
                Math.min(Math.max(limit, 1), 500));
    }

    // =====================================================================
    // dagli ordini
    // =====================================================================

    /**
     * {@code make_purchase_receipt}: modulo già compilato con quello che resta da ricevere degli
     * ordini indicati (tutti dello stesso fornitore), al prezzo dell'ordine.
     */
    public PurchaseReceipt.Form fromOrders(List<String> orderNames) {
        if (orderNames == null || orderNames.isEmpty()) {
            throw new ValidationError("Scegli almeno un ordine");
        }
        String supplier = null;
        String warehouse = null;
        List<PurchaseReceipt.Row> rows = new ArrayList<>();
        for (String n : new LinkedHashSet<>(orderNames)) {
            PurchaseOrder o = orders.find(n).orElseThrow(() -> new DocumentNotFound("Ordine al fornitore", n));
            if (!o.open()) {
                throw new ValidationError("L'ordine " + n + " non ha merce da ricevere ("
                        + statusLabel(o.status()) + ")");
            }
            if (supplier != null && !supplier.equals(o.supplier())) {
                throw new ValidationError("Gli ordini sono di fornitori diversi: un ricevimento è di un solo fornitore");
            }
            supplier = o.supplier();
            if (warehouse == null) warehouse = o.setWarehouse();
            for (PurchaseOrder.Item i : o.items()) {
                if (i.pendingQty() > 0) {
                    rows.add(new PurchaseReceipt.Row(i.itemCode(), null, i.pendingQty(), i.uom(), i.netRate(),
                            i.vatRate(), i.warehouse(), i.name(), null, null, null, null));
                }
            }
        }
        return new PurchaseReceipt.Form(supplier, LocalDate.now(clock), warehouse, null, null, rows);
    }

    // =====================================================================
    // bozza
    // =====================================================================

    @Transactional
    public PurchaseReceipt create(PurchaseReceipt.Form form, String owner, boolean submit) {
        LocalDate date = form.postingDate() == null ? LocalDate.now(clock) : form.postingDate();
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationError("La merce non può essere ricevuta in una data futura");
        }
        String name = naming.next(NAMING_SERIES, date);
        Validated v = validate(form, date, name);
        repository.insert(v.header(name, owner));
        repository.replaceItems(name, v.items());
        return submit ? submit(name, owner) : get(name);
    }

    @Transactional
    public PurchaseReceipt update(String name, PurchaseReceipt.Form form) {
        PurchaseReceipt current = get(name);
        requireDraft(current);
        LocalDate date = form.postingDate() == null ? current.postingDate() : form.postingDate();
        if (date.getYear() != current.postingDate().getYear()) {
            throw new ValidationError("La data deve restare nell'anno " + current.postingDate().getYear()
                    + " della numerazione");
        }
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationError("La merce non può essere ricevuta in una data futura");
        }
        Validated v = validate(form, date, name);
        repository.updateHeader(v.header(name, current.owner()));
        repository.replaceItems(name, v.items());
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        PurchaseReceipt p = get(name);
        if (!p.draft()) {
            throw new ValidationError("Si elimina solo un ricevimento in bozza; uno confermato si annulla");
        }
        repository.delete(name);
    }

    private record Validated(String supplier, LocalDate date, String warehouse, String ddt, String remarks,
                             List<PurchaseReceipt.Item> items) {
        PurchaseReceipt header(String name, String owner) {
            return new PurchaseReceipt(name, supplier, null, date, warehouse, ddt, false, null,
                    PurchaseReceipt.DRAFT, 0, 0, 0, null, remarks, owner, null, null, List.of());
        }
    }

    private Validated validate(PurchaseReceipt.Form form, LocalDate date, String self) {
        Supplier supplier = suppliers.requireActive(form.supplier());
        String setWarehouse = blankToNull(form.setWarehouse());
        if (setWarehouse == null) setWarehouse = stockSettings.get().defaultWarehouse();
        if (setWarehouse == null) {
            throw new ValidationError("Indica il magazzino in cui entra la merce");
        }
        warehouses.validateForTransaction(setWarehouse);
        if (form.items() == null || form.items().isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        double defaultVat = settings.get().defaultVatRate();
        List<PurchaseReceipt.Item> rows = new ArrayList<>();
        int idx = 0;
        for (PurchaseReceipt.Row row : form.items()) {
            if (row == null || (blank(row.itemCode()) && blank(row.barcode()) && row.purchaseOrderItem() == null)) {
                continue;
            }
            idx++;
            String where = "Riga " + idx + ": ";
            double qty = row.qty() == null ? 0 : row.qty();
            if (qty == 0) {
                continue; // nel modulo dall'ordine, la riga non arrivata si lascia a zero
            }
            if (qty < 0) {
                throw new ValidationError(where + "la quantità non può essere negativa");
            }
            PurchaseOrder.Item poItem = null;
            String poName = null;
            if (row.purchaseOrderItem() != null) {
                poItem = orders.item(row.purchaseOrderItem())
                        .orElseThrow(() -> new ValidationError(where + "la riga d'ordine non esiste più"));
                poName = orders.parentOf(row.purchaseOrderItem()).orElseThrow();
                PurchaseOrder po = orders.find(poName).orElseThrow();
                if (!po.open() && !PurchaseOrder.COMPLETED.equals(po.status())) {
                    throw new ValidationError(where + "l'ordine " + poName + " non è da ricevere ("
                            + statusLabel(po.status()) + ")");
                }
                if (!po.supplier().equals(supplier.name())) {
                    throw new ValidationError(where + "l'ordine " + poName + " è di un altro fornitore");
                }
            }
            String code = blankToNull(row.itemCode());
            String uom = blankToNull(row.uom());
            if (code == null && poItem != null) code = poItem.itemCode();
            if (code == null) {
                var match = items.findByBarcode(row.barcode().strip())
                        .orElseThrow(() -> new ValidationError(where + "nessun articolo con il codice a barre " + row.barcode()));
                code = match.itemCode();
                if (uom == null) uom = match.uom();
            }
            if (poItem != null && !poItem.itemCode().equals(code)) {
                throw new ValidationError(where + "la riga d'ordine è di " + poItem.itemCode() + ", non di " + code);
            }
            String c = code;
            Item item = items.find(code).orElseThrow(() -> new ValidationError(where + "l'articolo " + c + " non esiste"));
            if (!Boolean.TRUE.equals(item.isStockItem())) {
                throw new ValidationError(where + code + " non si tiene a magazzino");
            }
            if (uom == null) uom = poItem != null ? poItem.uom() : null;
            double cf;
            double rate;
            if (poItem != null) {
                if (uom == null) uom = poItem.uom();
                cf = itemSuppliers.cf(code, item.stockUom(), uom);
                rate = row.rate() != null ? row.rate() : Money.rate(poItem.netRate() / poItem.conversionFactor() * cf);
            } else {
                ItemSupplierService.Quote q = itemSuppliers.quote(code, supplier.name(), uom);
                uom = q.uom();
                cf = q.conversionFactor();
                rate = row.rate() != null ? row.rate() : q.rate();
            }
            if (rate < 0) {
                throw new ValidationError(where + "il prezzo non può essere negativo");
            }
            double vat = row.vatRate() != null ? row.vatRate() : poItem != null ? poItem.vatRate() : defaultVat;
            String wh = blankToNull(row.warehouse());
            if (wh == null) wh = setWarehouse;
            else if (!wh.equals(setWarehouse)) warehouses.validateForTransaction(wh);
            double stockQty = Money.qty(qty * cf);
            rows.add(new PurchaseReceipt.Item(null, idx, code, item.itemName(), qty, uom, item.stockUom(), cf, stockQty,
                    Money.rate(rate), Money.eur(qty * rate), vat, wh, poName,
                    poItem == null ? null : poItem.name(), null, 0, 0, blankToNull(row.batchNo()), row.expiryDate(),
                    blankToNull(row.serialNo()), blankToNull(row.remarks())));
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Indica la quantità arrivata di almeno un articolo");
        }
        checkOverReceipt(rows);
        return new Validated(supplier.name(), date, setWarehouse, blankToNull(form.supplierDeliveryNote()),
                blankToNull(form.remarks()), rows);
    }

    /**
     * {@code limits_crossed_error}: per ogni riga d'ordine, ricevuto finora più questo ricevimento
     * non supera l'ordinato più la tolleranza delle impostazioni.
     */
    private void checkOverReceipt(List<PurchaseReceipt.Item> rows) {
        double allowance = settings.get().overReceiptAllowance();
        Map<UUID, Double> byLine = new HashMap<>();
        for (PurchaseReceipt.Item r : rows) {
            if (r.purchaseOrderItem() != null) byLine.merge(r.purchaseOrderItem(), r.stockQty(), Double::sum);
        }
        for (var e : byLine.entrySet()) {
            PurchaseOrder.Item po = orders.item(e.getKey()).orElseThrow();
            double received = po.receivedQty() * po.conversionFactor();
            double max = po.stockQty() * (1 + allowance / 100);
            if (received + e.getValue() > max + 1e-6) {
                double left = Math.max(po.stockQty() - received, 0);
                String parent = orders.parentOf(po.name()).orElse("");
                throw new ValidationError(po.itemName() + ": dell'ordine " + parent + " restano da ricevere "
                        + num(left) + " " + po.stockUom() + (allowance > 0
                        ? " (con la tolleranza del " + num(allowance) + " % al massimo " + num(Math.max(max - received, 0)) + ")"
                        : "") + ", non " + num(e.getValue()) + ". Se ne è arrivata di più, aggiungi una riga senza ordine.");
            }
        }
    }

    // =====================================================================
    // conferma e annullamento
    // =====================================================================

    /**
     * Conferma: carico di magazzino al prezzo netto del fornitore, ricevuto sull'ordine,
     * ultimo prezzo d'acquisto e, se mancava, fornitore abituale dell'articolo.
     */
    @Transactional
    public PurchaseReceipt submit(String name, String user) {
        PurchaseReceipt p = get(name);
        requireDraft(p);
        // si rivalida: nel frattempo può essere arrivata altra merce dello stesso ordine
        checkOverReceipt(p.items());
        suppliers.requireActive(p.supplier());
        String supplierName = suppliers.get(p.supplier()).supplierName();
        List<StockEntry.Row> rows = new ArrayList<>();
        for (PurchaseReceipt.Item i : p.items()) {
            double perStock = i.rate() / i.conversionFactor();
            rows.add(new StockEntry.Row(i.itemCode(), null, null, i.warehouse(), i.qty(), i.uom(), perStock,
                    i.rate() == 0, i.batchNo(), i.expiryDate(), i.serialNo()));
        }
        String remarks = "Ricevimento " + name + " da " + supplierName
                + (p.supplierDeliveryNote() == null ? "" : ", DDT " + p.supplierDeliveryNote());
        StockEntry entry = stockEntries.createForPurchaseReceipt(form(StockEntry.MATERIAL_RECEIPT, p, remarks, rows),
                name, user);
        copyTracking(p, entry);
        repository.submit(name, entry.name(), user);
        Set<String> touchedOrders = new LinkedHashSet<>();
        for (PurchaseReceipt.Item i : p.items()) {
            if (i.purchaseOrderItem() != null) {
                PurchaseOrder.Item po = orders.item(i.purchaseOrderItem()).orElseThrow();
                orders.addReceived(po.name(), i.stockQty() / po.conversionFactor());
                touchedOrders.add(i.purchaseOrder());
            }
            itemSuppliers.recordPurchase(i.itemCode(), p.supplier(), i.rate() / i.conversionFactor(), p.postingDate());
        }
        touchedOrders.forEach(orderService::updateStatus);
        return get(name);
    }

    /** Annullamento (solo titolare): il carico si annulla e il ricevuto torna sull'ordine. */
    @Transactional
    public PurchaseReceipt cancel(String name) {
        PurchaseReceipt p = get(name);
        if (p.draft()) {
            throw new ValidationError("Il ricevimento è in bozza: si può eliminare");
        }
        if (PurchaseReceipt.CANCELLED.equals(p.status())) {
            throw new ValidationError("Il ricevimento " + name + " è già annullato");
        }
        if (repository.hasActiveInvoices(name)) {
            throw new ValidationError("Il ricevimento " + name + " è in una fattura: annulla prima la fattura");
        }
        List<String> returns = repository.activeReturns(name);
        if (!returns.isEmpty()) {
            throw new ValidationError("Del ricevimento " + name + " c'è un reso (" + String.join(", ", returns)
                    + "): annulla prima il reso");
        }
        stockEntries.cancelForPurchaseReceipt(p.stockEntry());
        repository.setStatus(name, PurchaseReceipt.CANCELLED);
        Set<String> touchedOrders = new LinkedHashSet<>();
        for (PurchaseReceipt.Item i : p.items()) {
            if (i.returnOf() != null) {
                repository.addReturned(i.returnOf(), -i.qty());
            }
            if (i.purchaseOrderItem() != null) {
                PurchaseOrder.Item po = orders.item(i.purchaseOrderItem()).orElseThrow();
                double sign = p.isReturn() ? 1 : -1;
                orders.addReceived(po.name(), sign * i.stockQty() / po.conversionFactor());
                touchedOrders.add(i.purchaseOrder());
            }
        }
        if (p.isReturn()) {
            repository.refreshPerBilled(p.returnAgainst());
        }
        touchedOrders.forEach(orderService::updateStatus);
        return get(name);
    }

    // =====================================================================
    // reso al fornitore
    // =====================================================================

    /**
     * Reso: le righe indicate escono dal magazzino (stesso lotto, numeri di serie indicati) e
     * tornano "da ricevere" sull'ordine. Si conferma subito.
     */
    @Transactional
    public PurchaseReceipt createReturn(String receiptName, PurchaseReceipt.ReturnForm form, String user) {
        PurchaseReceipt original = get(receiptName);
        if (original.isReturn()) {
            throw new ValidationError(receiptName + " è già un reso");
        }
        if (!PurchaseReceipt.COMPLETED.equals(original.status())) {
            throw new ValidationError("Si rende merce solo da un ricevimento confermato");
        }
        if (form.items() == null || form.items().isEmpty()) {
            throw new ValidationError("Indica cosa rendere");
        }
        LocalDate date = form.postingDate() == null ? LocalDate.now(clock) : form.postingDate();
        if (date.isBefore(original.postingDate())) {
            throw new ValidationError("Il reso non può essere prima del ricevimento (" + original.postingDate() + ")");
        }
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationError("Il reso non può avere una data futura");
        }
        Map<UUID, PurchaseReceipt.Item> byId = new HashMap<>();
        original.items().forEach(i -> byId.put(i.name(), i));
        List<PurchaseReceipt.Item> rows = new ArrayList<>();
        int idx = 0;
        for (PurchaseReceipt.ReturnRow r : form.items()) {
            double qty = r.qty() == null ? 0 : r.qty();
            if (qty == 0) continue;
            PurchaseReceipt.Item o = byId.get(r.receiptItem());
            if (o == null) {
                throw new ValidationError("La riga da rendere non è del ricevimento " + receiptName);
            }
            String where = o.itemName() + ": ";
            if (qty < 0) {
                throw new ValidationError(where + "la quantità da rendere non può essere negativa");
            }
            double left = Money.qty(o.qty() - o.returnedQty());
            if (qty > left + 1e-9) {
                throw new ValidationError(where + "si possono rendere al massimo " + num(left) + " " + o.uom());
            }
            String serials = null;
            List<String> received = SerialNoService.parse(o.serialNo());
            if (!received.isEmpty()) {
                List<String> chosen = SerialNoService.parse(r.serialNo());
                if (chosen.isEmpty() && qty == o.qty() && o.returnedQty() == 0) {
                    chosen = received;
                }
                if (chosen.isEmpty()) {
                    throw new ValidationError(where + "indica i numeri di serie dei pezzi resi");
                }
                for (String s : chosen) {
                    if (!received.contains(s)) {
                        throw new ValidationError(where + "il numero di serie " + s + " non è arrivato con questo ricevimento");
                    }
                }
                serials = SerialNoService.join(chosen);
            }
            idx++;
            double stockQty = Money.qty(qty * o.conversionFactor());
            rows.add(new PurchaseReceipt.Item(null, idx, o.itemCode(), o.itemName(), qty, o.uom(), o.stockUom(),
                    o.conversionFactor(), stockQty, o.rate(), Money.eur(qty * o.rate()), o.vatRate(), o.warehouse(),
                    o.purchaseOrder(), o.purchaseOrderItem(), o.name(), 0, 0, o.batchNo(), null, serials, null));
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Indica la quantità da rendere di almeno un articolo");
        }
        String name = naming.next(RETURN_SERIES, date);
        PurchaseReceipt header = new PurchaseReceipt(name, original.supplier(), null, date, original.setWarehouse(),
                original.supplierDeliveryNote(), true, receiptName, PurchaseReceipt.DRAFT, 0, 0, 0, null,
                blankToNull(form.remarks()), user, null, null, List.of());
        repository.insert(header);
        repository.replaceItems(name, rows);

        List<StockEntry.Row> stockRows = new ArrayList<>();
        for (PurchaseReceipt.Item i : rows) {
            stockRows.add(new StockEntry.Row(i.itemCode(), null, i.warehouse(), null, i.qty(), i.uom(), null, false,
                    i.batchNo(), null, i.serialNo()));
        }
        String supplierName = suppliers.get(original.supplier()).supplierName();
        PurchaseReceipt draft = get(name);
        StockEntry entry = stockEntries.createForPurchaseReceipt(form(StockEntry.MATERIAL_ISSUE, draft,
                "Reso " + name + " a " + supplierName + " (ricevimento " + receiptName + ")"
                        + (draft.remarks() == null ? "" : ": " + draft.remarks()), stockRows), name, user);
        repository.submit(name, entry.name(), user);
        Set<String> touchedOrders = new LinkedHashSet<>();
        for (PurchaseReceipt.Item i : rows) {
            repository.addReturned(i.returnOf(), i.qty());
            if (i.purchaseOrderItem() != null) {
                PurchaseOrder.Item po = orders.item(i.purchaseOrderItem()).orElseThrow();
                orders.addReceived(po.name(), -i.stockQty() / po.conversionFactor());
                touchedOrders.add(i.purchaseOrder());
            }
        }
        repository.refreshPerBilled(receiptName);
        touchedOrders.forEach(orderService::updateStatus);
        return get(name);
    }

    // ---------- comuni ----------

    private StockEntry.Form form(String purpose, PurchaseReceipt p, String remarks, List<StockEntry.Row> rows) {
        boolean today = p.postingDate().equals(LocalDate.now(clock));
        return new StockEntry.Form(purpose, !today, p.postingDate(), today ? null : LocalTime.NOON, null, null,
                remarks, rows);
    }

    /** Lotti e numeri di serie creati dal carico tornano sulle righe del ricevimento. */
    private void copyTracking(PurchaseReceipt p, StockEntry entry) {
        List<PurchaseReceipt.Item> rows = p.items();
        List<StockEntry.Detail> details = entry.items();
        for (int k = 0; k < rows.size() && k < details.size(); k++) {
            StockEntry.Detail d = details.get(k);
            repository.setTracking(rows.get(k).name(), d.batchNo(), d.expiryDate(), d.serialNo());
        }
    }

    static String statusLabel(String status) {
        return switch (status) {
            case PurchaseOrder.DRAFT -> "in bozza";
            case PurchaseOrder.TO_RECEIVE -> "da ricevere";
            case PurchaseOrder.COMPLETED -> "ricevuto tutto";
            case PurchaseOrder.CLOSED -> "chiuso";
            case PurchaseOrder.CANCELLED -> "annullato";
            default -> status;
        };
    }

    static String num(double v) {
        double r = Money.qty(v);
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r).replace('.', ',');
    }

    private static void requireDraft(PurchaseReceipt p) {
        if (!p.draft()) {
            throw new ValidationError("Il ricevimento " + p.name() + " non è più in bozza");
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }
}
