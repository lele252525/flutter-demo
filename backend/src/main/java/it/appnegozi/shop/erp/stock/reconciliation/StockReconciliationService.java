/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_reconciliation/stock_reconciliation.py:
 * validate, remove_items_with_no_change, calculate_difference_amount, validate_data,
 * validate_opening_stock, set_total_qty_and_amount, on_submit, on_cancel, update_stock_ledger,
 * get_sle_for_items, update_rate_on_stock_reconciliation; erpnext/stock/doctype/item/item.py:
 * create_opening_stock_reconciliation). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; niente dimensioni, "Adjustment Entry" e contabilità.
 * Lotti e seriali come in ERPNext v14 (get_sle_for_serialized_items, righe con batch_no): si
 * registra la differenza come un movimento, invece di imporre il saldo dell'articolo.
 */
package it.appnegozi.shop.erp.stock.reconciliation;

import it.appnegozi.shop.erp.core.DocStatus;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.Posting;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.batch.BatchService;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.ledger.StockLedger;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerEntry;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerRepository;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static it.appnegozi.shop.erp.core.Flt.CURRENCY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.QTY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;

/**
 * Inventari e giacenze iniziali. Si indica quanta merce c'è davvero (e, se
 * serve, a che costo): alla conferma il registro "impone" quel saldo.
 */
@Service
public class StockReconciliationService {

    public static final String NAMING_SERIES = "MAT-RECO-.YYYY.-";

    private final StockReconciliationRepository repository;
    private final ItemRepository items;
    private final WarehouseService warehouses;
    private final SetupService setup;
    private final StockLedger ledger;
    private final StockLedgerRepository ledgerRepository;
    private final NamingSeries naming;
    private final BatchService batches;
    private final SerialNoService serials;
    private final Clock clock;

    public StockReconciliationService(StockReconciliationRepository repository, ItemRepository items,
                                      WarehouseService warehouses, SetupService setup, StockLedger ledger,
                                      StockLedgerRepository ledgerRepository, NamingSeries naming,
                                      BatchService batches, SerialNoService serials, Clock clock) {
        this.repository = repository;
        this.items = items;
        this.warehouses = warehouses;
        this.setup = setup;
        this.ledger = ledger;
        this.ledgerRepository = ledgerRepository;
        this.naming = naming;
        this.batches = batches;
        this.serials = serials;
        this.clock = clock;
    }

    public StockReconciliation get(String name) {
        return repository.find(name).orElseThrow(() -> new DocumentNotFound("Inventario", name));
    }

    public List<StockReconciliationRepository.Summary> list(Integer docstatus, int limit) {
        return repository.list(docstatus, Math.min(Math.max(limit, 1), 500));
    }

    @Transactional
    public StockReconciliation create(StockReconciliation.Form form, String owner) {
        Posting posting = Posting.of(form.setPostingTime(), form.postingDate(), form.postingTime(), clock);
        String name = naming.next(NAMING_SERIES, posting.date());
        repository.save(validate(name, form, posting, DocStatus.DRAFT, owner), true);
        return get(name);
    }

    @Transactional
    public StockReconciliation update(String name, StockReconciliation.Form form) {
        StockReconciliation current = get(name);
        requireDraft(current);
        Posting posting = Posting.of(form.setPostingTime(), form.postingDate(), form.postingTime(), clock);
        repository.save(validate(name, form, posting, DocStatus.DRAFT, current.owner()), false);
        return get(name);
    }

    @Transactional
    public StockReconciliation createAndSubmit(StockReconciliation.Form form, String owner) {
        return submit(create(form, owner).name());
    }

    /** {@code on_submit}: scrive una voce per riga che "impone" il saldo contato. */
    @Transactional
    public StockReconciliation submit(String name) {
        StockReconciliation draft = get(name);
        requireDraft(draft);
        Posting posting = Posting.of(draft.setPostingTime(), draft.postingDate(), draft.postingTime(), clock);
        StockReconciliation reco = validate(name, toForm(draft), posting, DocStatus.SUBMITTED, draft.owner());
        repository.save(reco, false);
        reco = get(name);

        // lotti nuovi (codice indicato o automatico) prima di scrivere il registro
        List<StockReconciliation.Detail> resolved = new ArrayList<>();
        for (StockReconciliation.Detail row : reco.items()) {
            Item item = items.find(row.itemCode()).orElseThrow();
            if (item.batched() && (row.batchNo() == null || batches.find(row.batchNo()).isEmpty())) {
                row = row.withBatch(batches.create(item.itemCode(), row.batchNo(), null, row.expiryDate(),
                        StockLedger.STOCK_RECONCILIATION, name).name());
            }
            resolved.add(row);
        }
        reco = new StockReconciliation(reco.name(), reco.purpose(), reco.postingDate(), reco.postingTime(),
                reco.setPostingTime(), reco.setWarehouse(), reco.differenceAmount(), reco.remarks(), reco.docstatus(),
                reco.owner(), resolved);
        repository.save(reco, false);

        List<StockLedgerEntry> entries = new ArrayList<>();
        for (StockReconciliation.Detail row : reco.items()) {
            if (row.batchNo() != null || row.serialNo() != null || row.currentSerialNo() != null) {
                entries.addAll(trackedEntries(reco, row, posting));
                continue;
            }
            var previous = ledgerRepository.lastOnOrBefore(row.itemCode(), row.warehouse(), posting.datetime());
            double qty = row.qty() != null ? row.qty() : previous.map(p -> p.qtyAfterTransaction).orElse(0.0);
            double rate = row.valuationRate() != null ? row.valuationRate() : previous.map(p -> p.valuationRate).orElse(0.0);
            if (qty > 0 && rate == 0) {
                throw new ValidationError("Riga " + row.idx() + ": indica il costo di " + row.itemCode());
            }
            // update_stock_ledger: niente da registrare se non cambia nulla
            if (previous.isPresent() && previous.get().qtyAfterTransaction == qty && previous.get().valuationRate == rate) {
                continue;
            }
            if (previous.isEmpty() && qty == 0) {
                continue;
            }
            StockLedgerEntry sle = new StockLedgerEntry();
            sle.itemCode = row.itemCode();
            sle.warehouse = row.warehouse();
            sle.postingDate = reco.postingDate();
            sle.postingTime = reco.postingTime();
            sle.voucherType = StockLedger.STOCK_RECONCILIATION;
            sle.voucherNo = reco.name();
            sle.voucherDetailNo = row.name();
            sle.actualQty = 0;                     // l'inventario non "muove": fissa il saldo
            sle.qtyAfterTransaction = flt(qty, QTY_PRECISION);
            sle.valuationRate = rate;
            entries.add(sle);
        }
        if (entries.isEmpty()) {
            throw new ValidationError("Nessuna voce di magazzino da registrare: le quantità e i costi non cambiano");
        }
        ledger.makeSlEntries(entries);
        afterLedger(reco);
        return get(name);
    }

    /**
     * Righe a lotti o con numeri di serie: si registra la differenza. Per i seriali escono i
     * pezzi che non sono stati trovati ed entrano quelli nuovi (get_sle_for_serialized_items).
     */
    private List<StockLedgerEntry> trackedEntries(StockReconciliation reco, StockReconciliation.Detail row,
                                                  Posting posting) {
        List<StockLedgerEntry> result = new ArrayList<>();
        double rate = row.valuationRate() == null ? 0 : row.valuationRate();
        if (row.serialNo() != null || row.currentSerialNo() != null) {
            List<String> counted = SerialNoService.parse(row.serialNo());
            List<String> before = serials.inWarehouseAt(row.itemCode(), row.warehouse(), posting.datetime());
            List<String> out = before.stream().filter(sn -> !counted.contains(sn)).toList();
            List<String> in = counted.stream().filter(sn -> !before.contains(sn)).toList();
            if (!out.isEmpty()) {
                StockLedgerEntry sle = trackedSle(reco, row, -out.size(), 0);
                sle.serialNos = out;
                result.add(sle);
            }
            if (!in.isEmpty()) {
                StockLedgerEntry sle = trackedSle(reco, row, in.size(), rate);
                sle.serialNos = in;
                result.add(sle);
            }
            return result;
        }
        double current = batches.qty(row.batchNo(), row.warehouse(), posting.datetime());
        double delta = flt((row.qty() == null ? current : row.qty()) - current, QTY_PRECISION);
        if (delta != 0) {
            result.add(trackedSle(reco, row, delta, delta > 0 ? rate : 0));
        }
        return result;
    }

    private static StockLedgerEntry trackedSle(StockReconciliation reco, StockReconciliation.Detail row, double qty,
                                               double incomingRate) {
        StockLedgerEntry sle = new StockLedgerEntry();
        sle.itemCode = row.itemCode();
        sle.warehouse = row.warehouse();
        sle.postingDate = reco.postingDate();
        sle.postingTime = reco.postingTime();
        sle.voucherType = StockLedger.STOCK_RECONCILIATION;
        sle.voucherNo = reco.name();
        sle.voucherDetailNo = row.name();
        sle.actualQty = qty;
        sle.incomingRate = incomingRate;
        sle.batchNo = row.batchNo();
        return sle;
    }

    /** Dopo conferma o annullamento: nessun lotto sotto zero, ogni numero di serie al suo posto. */
    private void afterLedger(StockReconciliation reco) {
        List<BatchService.BatchWarehouse> touched = new ArrayList<>();
        Set<String> serialNos = new java.util.LinkedHashSet<>();
        for (StockReconciliation.Detail d : reco.items()) {
            if (d.batchNo() != null) touched.add(new BatchService.BatchWarehouse(d.batchNo(), d.warehouse()));
            serialNos.addAll(SerialNoService.parse(d.serialNo()));
            serialNos.addAll(SerialNoService.parse(d.currentSerialNo()));
        }
        batches.validateBalances(touched);
        serials.refresh(serialNos);
    }

    @Transactional
    public StockReconciliation cancel(String name) {
        StockReconciliation reco = get(name);
        if (reco.docstatus() != DocStatus.SUBMITTED.value()) {
            throw new ValidationError("Si possono annullare solo gli inventari confermati");
        }
        repository.setDocstatus(name, DocStatus.CANCELLED.value());
        ledger.cancel(StockLedger.STOCK_RECONCILIATION, name);
        afterLedger(reco);
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        StockReconciliation reco = get(name);
        if (reco.docstatus() == DocStatus.SUBMITTED.value()) {
            throw new ValidationError("Un inventario confermato non si elimina: prima va annullato");
        }
        repository.delete(name);
    }

    /** Giacenza iniziale di un nuovo articolo (item.py: set_opening_stock). */
    @Transactional
    public StockReconciliation createOpeningStock(String itemCode, String warehouse, double qty, double rate,
                                                  String owner) {
        var form = new StockReconciliation.Form(StockReconciliation.OPENING_STOCK, false, null, null, warehouse,
                "Giacenza iniziale", List.of(new StockReconciliation.Row(itemCode, null, warehouse, qty, rate)));
        return createAndSubmit(form, owner);
    }

    // =====================================================================
    // validate
    // =====================================================================

    private StockReconciliation validate(String name, StockReconciliation.Form form, Posting posting,
                                         DocStatus status, String owner) {
        String purpose = form.purpose() == null || form.purpose().isBlank()
                ? StockReconciliation.STOCK_RECONCILIATION : form.purpose();
        if (!List.of(StockReconciliation.STOCK_RECONCILIATION, StockReconciliation.OPENING_STOCK).contains(purpose)) {
            throw new ValidationError("Tipo di inventario non valido: " + purpose);
        }
        if (form.items() == null || form.items().isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        String setWarehouse = blankToNull(form.setWarehouse());

        List<String> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<StockReconciliation.Detail> changed = new ArrayList<>();
        List<StockReconciliation.Detail> previous = repository.details(name);
        int rowNumber = 0;
        double difference = 0;

        for (StockReconciliation.Row row : form.items()) {
            rowNumber++;
            String where = "Riga " + rowNumber + ": ";

            String itemCode = blankToNull(row.itemCode());
            if (itemCode == null && blankToNull(row.barcode()) != null) {
                itemCode = items.findByBarcode(row.barcode().strip()).map(m -> m.itemCode()).orElse(null);
            }
            String warehouse = blankToNull(row.warehouse()) != null ? row.warehouse().strip() : setWarehouse;
            if (itemCode == null) {
                errors.add(where + "manca l'articolo");
                continue;
            }
            if (warehouse == null) {
                errors.add(where + "manca il magazzino");
                continue;
            }
            // validate_data
            String batch = blankToNull(row.batchNo());
            if (!seen.add(itemCode + "\u0000" + warehouse + "\u0000" + (batch == null ? "" : batch))) {
                errors.add(where + itemCode + " in " + warehouse + (batch == null ? "" : " lotto " + batch)
                        + " compare più volte");
                continue;
            }
            String code = itemCode;
            Item item = items.find(code).orElse(null);
            if (item == null) {
                errors.add(where + "l'articolo " + code + " non esiste");
                continue;
            }
            if (Boolean.TRUE.equals(item.disabled())) {
                errors.add(where + "l'articolo " + code + " è disattivato");
                continue;
            }
            if (!item.stockItem()) {
                errors.add(where + code + " non è un articolo di magazzino");
                continue;
            }
            if (item.template()) {
                errors.add(where + code + " è un modello: conta le sue varianti");
                continue;
            }
            try {
                warehouses.validateForTransaction(warehouse);
            } catch (ValidationError e) {
                errors.add(where + e.getMessage());
                continue;
            }
            Double qty = row.qty();
            Double rate = row.valuationRate();
            if (qty == null && rate == null) {
                errors.add(where + "indica la quantità contata o il costo");
                continue;
            }
            if (qty != null && qty < 0) {
                errors.add(where + "la quantità non può essere negativa");
                continue;
            }
            if (rate != null && rate < 0) {
                errors.add(where + "il costo non può essere negativo");
                continue;
            }
            if (qty != null && setup.requireEnabledUom(item.stockUom()).mustBeWholeNumber() && qty != Math.rint(qty)) {
                errors.add(where + "la quantità di " + code + " in " + item.stockUom() + " deve essere un numero intero");
                continue;
            }
            // validate_opening_stock
            if (StockReconciliation.OPENING_STOCK.equals(purpose) && repository.hasLedgerEntries(code, warehouse)
                    && status == DocStatus.SUBMITTED) {
                errors.add(where + code + " ha già movimenti in " + warehouse + ": la giacenza iniziale non serve");
                continue;
            }

            // ---- lotti e numeri di serie ----
            List<String> serialList;
            try {
                serialList = SerialNoService.parse(row.serialNo());
            } catch (ValidationError e) {
                errors.add(where + e.getMessage());
                continue;
            }
            LocalDate expiry = null;
            String currentSerialText = null;
            double[] balance = ledger.balanceAt(code, warehouse, posting.datetime());
            double currentQty = balance[0];
            double currentRate = balance[1];
            if (!item.batched() && batch != null) {
                errors.add(where + code + " non è gestito a lotti");
                continue;
            }
            if (!item.serialized() && !serialList.isEmpty()) {
                errors.add(where + code + " non ha numeri di serie");
                continue;
            }
            if (item.batched() && item.serialized()) {
                errors.add(where + code + " ha lotti e numeri di serie: correggi la giacenza con carichi e scarichi");
                continue;
            }
            if (item.batched()) {
                var existing = batch == null ? java.util.Optional.<BatchService.Batch>empty() : batches.find(batch);
                if (existing.isPresent() && !existing.get().item().equals(code)) {
                    errors.add(where + "il lotto " + batch + " è di un altro articolo");
                    continue;
                }
                if (existing.isEmpty()) {
                    if (batch == null && !Boolean.TRUE.equals(item.createNewBatch())) {
                        errors.add(where + "indica il lotto di " + code);
                        continue;
                    }
                    expiry = row.expiryDate();
                    if (Boolean.TRUE.equals(item.hasExpiryDate()) && expiry == null && item.shelfLifeInDays() == null) {
                        errors.add(where + "indica la scadenza del lotto nuovo di " + code);
                        continue;
                    }
                    currentQty = 0;
                } else {
                    currentQty = batches.qty(batch, warehouse, posting.datetime());
                    expiry = existing.get().expiryDate();
                }
                if (qty == null) {
                    errors.add(where + "indica la quantità contata del lotto");
                    continue;
                }
            }
            if (item.serialized()) {
                List<String> before = serials.inWarehouseAt(code, warehouse, posting.datetime());
                if (qty != null && qty != serialList.size()) {
                    errors.add(where + "hai contato " + (long) (double) qty + " pezzi ma indicato " + serialList.size()
                            + " numeri di serie");
                    continue;
                }
                try {
                    serials.validateBelongTo(code, serialList);
                } catch (ValidationError e) {
                    errors.add(where + e.getMessage());
                    continue;
                }
                qty = (double) serialList.size();
                currentQty = before.size();
                currentSerialText = SerialNoService.join(before);
                if (new java.util.HashSet<>(before).equals(new java.util.HashSet<>(serialList))) {
                    continue; // gli stessi pezzi: niente da registrare
                }
            }

            // remove_items_with_no_change
            boolean qtySame = qty == null || flt(qty, QTY_PRECISION) == flt(currentQty, QTY_PRECISION);
            boolean rateSame = rate == null || flt(rate, CURRENCY_PRECISION) == flt(currentRate, CURRENCY_PRECISION)
                    || item.batched(); // a lotti l'inventario corregge le quantità: il costo vale per la merce in più
            if (qtySame && rateSame && !(item.batched() && batch == null)) {
                continue; // nessun cambiamento: la riga si toglie
            }
            if (qty == null) qty = currentQty;
            if (rate == null && (currentRate != 0 || currentQty != 0)) rate = currentRate;
            // costo mancante: listino di acquisto, poi costo dell'articolo
            if ((rate == null || rate == 0) && qty > 0) {
                double fallback = ledgerRepository.buyingPricePerStockUom(code, posting.date()).orElse(0.0);
                if (fallback == 0 && item.valuationRate() != null) fallback = item.valuationRate();
                if (fallback != 0) rate = fallback;
            }
            double newRate = rate == null ? 0 : rate;
            double amount = flt(qty * newRate, CURRENCY_PRECISION);
            double currentAmount = flt(currentQty * currentRate, CURRENCY_PRECISION);
            difference += amount - currentAmount;

            int idx = changed.size() + 1;
            UUID detailName = idx <= previous.size() ? previous.get(idx - 1).name() : UUID.randomUUID();
            changed.add(new StockReconciliation.Detail(detailName, idx, code, item.itemName(), warehouse, qty, rate,
                    amount, currentQty, currentRate, currentAmount, flt(qty - currentQty, QTY_PRECISION),
                    flt(amount - currentAmount, CURRENCY_PRECISION), batch, expiry,
                    item.serialized() ? SerialNoService.join(serialList) : null, currentSerialText));
        }
        if (!errors.isEmpty()) {
            throw new ValidationError(String.join("\n", errors));
        }
        if (changed.isEmpty()) {
            throw new ValidationError("Nessun articolo cambia di quantità o di valore");
        }
        return new StockReconciliation(name, purpose, posting.date(), posting.time(), form.setPostingTime(),
                setWarehouse, flt(difference, CURRENCY_PRECISION), blankToNull(form.remarks()), status.value(), owner,
                changed);
    }

    private static void requireDraft(StockReconciliation r) {
        if (r.docstatus() != DocStatus.DRAFT.value()) {
            throw new ValidationError("L'inventario " + r.name() + " non è più una bozza: non si può modificare");
        }
    }

    private static StockReconciliation.Form toForm(StockReconciliation r) {
        return new StockReconciliation.Form(r.purpose(), r.setPostingTime(), r.postingDate(), r.postingTime(),
                r.setWarehouse(), r.remarks(), r.items().stream()
                .map(d -> new StockReconciliation.Row(d.itemCode(), null, d.warehouse(), d.qty(), d.valuationRate(),
                        d.batchNo(), d.expiryDate(), d.serialNo()))
                .toList());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
