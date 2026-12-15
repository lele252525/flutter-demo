/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_reconciliation/stock_reconciliation.py:
 * validate, remove_items_with_no_change, calculate_difference_amount, validate_data,
 * validate_opening_stock, set_total_qty_and_amount, on_submit, on_cancel, update_stock_ledger,
 * get_sle_for_items, update_rate_on_stock_reconciliation; erpnext/stock/doctype/item/item.py:
 * create_opening_stock_reconciliation). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; niente lotti, seriali, dimensioni e "Adjustment Entry";
 * niente contabilità.
 */
package it.appnegozi.shop.erp.stock.reconciliation;

import it.appnegozi.shop.erp.core.DocStatus;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.Posting;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.ledger.StockLedger;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerEntry;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerRepository;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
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
    private final Clock clock;

    public StockReconciliationService(StockReconciliationRepository repository, ItemRepository items,
                                      WarehouseService warehouses, SetupService setup, StockLedger ledger,
                                      StockLedgerRepository ledgerRepository, NamingSeries naming, Clock clock) {
        this.repository = repository;
        this.items = items;
        this.warehouses = warehouses;
        this.setup = setup;
        this.ledger = ledger;
        this.ledgerRepository = ledgerRepository;
        this.naming = naming;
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

        List<StockLedgerEntry> entries = new ArrayList<>();
        for (StockReconciliation.Detail row : reco.items()) {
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
        return get(name);
    }

    @Transactional
    public StockReconciliation cancel(String name) {
        StockReconciliation reco = get(name);
        if (reco.docstatus() != DocStatus.SUBMITTED.value()) {
            throw new ValidationError("Si possono annullare solo gli inventari confermati");
        }
        repository.setDocstatus(name, DocStatus.CANCELLED.value());
        ledger.cancel(StockLedger.STOCK_RECONCILIATION, name);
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
            if (!seen.add(itemCode + "\u0000" + warehouse)) {
                errors.add(where + itemCode + " in " + warehouse + " compare più volte");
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

            // remove_items_with_no_change
            double[] balance = ledger.balanceAt(code, warehouse, posting.datetime());
            double currentQty = balance[0];
            double currentRate = balance[1];
            boolean qtySame = qty == null || flt(qty, QTY_PRECISION) == flt(currentQty, QTY_PRECISION);
            boolean rateSame = rate == null || flt(rate, CURRENCY_PRECISION) == flt(currentRate, CURRENCY_PRECISION);
            if (qtySame && rateSame) {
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
                    flt(amount - currentAmount, CURRENCY_PRECISION)));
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
                .map(d -> new StockReconciliation.Row(d.itemCode(), null, d.warehouse(), d.qty(), d.valuationRate()))
                .toList());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
