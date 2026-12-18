/*
 * Tradotto da ERPNext (erpnext/stock/doctype/stock_entry/stock_entry.py: before_validate,
 * validate, validate_item, set_transfer_qty, calculate_rate_and_amount, set_rate_for_outgoing_items,
 * _set_incoming_item_rate, on_submit, on_cancel, update_stock_ledger, get_sle_for_source_warehouse,
 * get_sle_for_target_warehouse; services/material_receipt_issue.py, services/material_transfer.py;
 * stock_entry_detail/stock_entry_detail.py: validate_and_update_item_details;
 * erpnext/utilities/transaction_base.py: validate_uom_is_integer).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; solo carico, scarico e trasferimento; niente contabilità
 * e costi aggiuntivi; nel trasferimento origine e destinazione devono essere diverse.
 * Lotti e seriali come in ERPNext v14 (set_batch_nos, make_batches, validate_serialized_batch,
 * get_auto_batch_nos con FEFO): una riga senza lotto in uscita si divide sui lotti che scadono prima.
 */
package it.appnegozi.shop.erp.stock.entry;

import it.appnegozi.shop.erp.core.DocStatus;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.Posting;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.batch.BatchService;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.ledger.StockLedger;
import it.appnegozi.shop.erp.stock.ledger.StockLedgerEntry;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static it.appnegozi.shop.erp.core.Flt.CURRENCY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.QTY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;
import static it.appnegozi.shop.erp.stock.entry.StockEntry.MATERIAL_ISSUE;
import static it.appnegozi.shop.erp.stock.entry.StockEntry.MATERIAL_RECEIPT;
import static it.appnegozi.shop.erp.stock.entry.StockEntry.MATERIAL_TRANSFER;

/**
 * Movimenti di magazzino: carico, scarico, trasferimento. Ciclo di vita come
 * in ERPNext: bozza (si modifica) → confermato (scrive il registro) →
 * annullato (storna il registro).
 */
@Service
public class StockEntryService {

    public static final String NAMING_SERIES = "MAT-STE-.YYYY.-";

    private final StockEntryRepository repository;
    private final StockEntryAmounts amounts;
    private final ItemRepository items;
    private final WarehouseService warehouses;
    private final SetupService setup;
    private final StockLedger ledger;
    private final NamingSeries naming;
    private final BatchService batches;
    private final SerialNoService serials;
    private final StockSettingsRepository settings;
    private final Clock clock;

    public StockEntryService(StockEntryRepository repository, StockEntryAmounts amounts, ItemRepository items,
                             WarehouseService warehouses, SetupService setup, StockLedger ledger,
                             NamingSeries naming, BatchService batches, SerialNoService serials,
                             StockSettingsRepository settings, Clock clock) {
        this.repository = repository;
        this.amounts = amounts;
        this.items = items;
        this.warehouses = warehouses;
        this.setup = setup;
        this.ledger = ledger;
        this.naming = naming;
        this.batches = batches;
        this.serials = serials;
        this.settings = settings;
        this.clock = clock;
    }

    public StockEntry get(String name) {
        return repository.find(name).orElseThrow(() -> new DocumentNotFound("Movimento", name));
    }

    public List<StockEntryRepository.Summary> list(String purpose, Integer docstatus, String itemCode, int limit) {
        return repository.list(purpose, docstatus, itemCode, Math.min(Math.max(limit, 1), 500));
    }

    /** Nuova bozza. */
    @Transactional
    public StockEntry create(StockEntry.Form form, String owner) {
        if (StockEntry.MANUFACTURE.equals(form.purpose())) {
            throw new ValidationError("Un movimento di produzione nasce solo dalla conferma di un ordine di produzione");
        }
        return createDraft(form, owner);
    }

    private StockEntry createDraft(StockEntry.Form form, String owner) {
        Posting posting = Posting.of(form.setPostingTime(), form.postingDate(), form.postingTime(), clock);
        String name = naming.next(NAMING_SERIES, posting.date());
        StockEntry entry = validate(name, form, posting, DocStatus.DRAFT, owner);
        repository.save(entry, true);
        return get(name);
    }

    /** Modifica di una bozza. */
    @Transactional
    public StockEntry update(String name, StockEntry.Form form) {
        StockEntry current = get(name);
        requireDraft(current);
        if (StockEntry.MANUFACTURE.equals(form.purpose()) || StockEntry.MANUFACTURE.equals(current.purpose())) {
            throw new ValidationError("Un movimento di produzione si cambia solo dall'ordine di produzione");
        }
        Posting posting = Posting.of(form.setPostingTime(), form.postingDate(), form.postingTime(), clock);
        repository.save(validate(name, form, posting, DocStatus.DRAFT, current.owner()), false);
        return get(name);
    }

    /** Nuovo movimento confermato subito (es. carico veloce dall'app). */
    @Transactional
    public StockEntry createAndSubmit(StockEntry.Form form, String owner) {
        return submit(create(form, owner).name());
    }

    /** Conferma: ricalcola i costi, scrive il registro di magazzino. */
    @Transactional
    public StockEntry submit(String name) {
        StockEntry draft = get(name);
        requireDraft(draft);
        // si rivalida come in ERPNext: la merce disponibile e i costi possono essere cambiati
        Posting posting = Posting.of(draft.setPostingTime(), draft.postingDate(), draft.postingTime(), clock);
        StockEntry entry = validate(name, toForm(draft), posting, DocStatus.SUBMITTED, draft.owner());
        // make_batches / numeri di serie automatici: prima di scrivere il registro
        entry = resolveTracking(entry);
        // le righe mantengono lo stesso identificativo: servono al registro
        repository.save(entry, false);
        ledger.makeSlEntries(slEntries(get(name)));
        afterLedger(get(name));
        amounts.recalculateTotals(name);
        return get(name);
    }

    /**
     * Movimento di produzione di un ordine, confermato subito: righe con {@code sWarehouse}
     * = componenti che escono, l'unica riga con {@code tWarehouse} = prodotto finito, che entra
     * al valore dei componenti più {@code additionalCost} (lavorazioni).
     */
    @Transactional
    public StockEntry createManufacture(StockEntry.Form form, String workOrder, double additionalCost, String owner) {
        StockEntry draft = createDraft(form, owner);
        repository.setManufacture(draft.name(), workOrder, additionalCost);
        StockEntry entry = submit(draft.name());
        // il costo del prodotto finito l'ha calcolato il registro: si riporta sulla riga
        for (StockEntry.Detail d : entry.items()) {
            if (d.tWarehouse() != null) {
                double value = repository.incomingValue(entry.name(), d.name());
                double rate = d.transferQty() != 0 ? value / d.transferQty() : 0;
                repository.updateDetailRate(d.name(), rate, flt(value, CURRENCY_PRECISION), rate,
                        flt(value, CURRENCY_PRECISION));
            }
        }
        amounts.recalculateTotals(entry.name());
        return get(entry.name());
    }

    /** Storno di un ordine di produzione: si annulla il suo movimento. */
    @Transactional
    public StockEntry cancelManufacture(String name) {
        return cancelEntry(get(name));
    }

    /**
     * Carico di un ricevimento merce (o scarico di un reso al fornitore), confermato subito.
     * Lotti e numeri di serie automatici si risolvono come in un carico normale.
     */
    @Transactional
    public StockEntry createForPurchaseReceipt(StockEntry.Form form, String purchaseReceipt, String owner) {
        StockEntry draft = createDraft(form, owner);
        repository.setPurchaseReceipt(draft.name(), purchaseReceipt);
        return submit(draft.name());
    }

    /**
     * Scarico (o carico, per un reso) di un DDT o di una fattura accompagnatoria: creato e
     * confermato insieme, collegato al documento di vendita.
     */
    @Transactional
    public StockEntry createForSalesDocument(StockEntry.Form form, String deliveryNote, String salesInvoice,
                                             String owner) {
        StockEntry draft = createDraft(form, owner);
        repository.setSalesDocument(draft.name(), deliveryNote, salesInvoice);
        return submit(draft.name());
    }

    /** Storno del movimento di un DDT o di una fattura riaperti o annullati. */
    @Transactional
    public StockEntry cancelForSalesDocument(String name) {
        return cancelEntry(get(name));
    }

    /** Annullamento di un ricevimento merce: si annulla il suo movimento. */
    @Transactional
    public StockEntry cancelForPurchaseReceipt(String name) {
        return cancelEntry(get(name));
    }

    /** Annulla un movimento confermato: il registro viene stornato. */
    @Transactional
    public StockEntry cancel(String name) {
        StockEntry entry = get(name);
        if (StockEntry.MANUFACTURE.equals(entry.purpose())) {
            throw new ValidationError("È un movimento di produzione: si storna dall'ordine di produzione");
        }
        repository.purchaseReceiptOf(name).ifPresent(pr -> {
            throw new ValidationError("È il movimento del ricevimento " + pr + ": si annulla dal ricevimento");
        });
        repository.salesDocumentOf(name).ifPresent(doc -> {
            throw new ValidationError("Il movimento è stato creato dal documento di vendita " + doc
                    + ": si riapre o si annulla da lì");
        });
        return cancelEntry(entry);
    }

    private StockEntry cancelEntry(StockEntry entry) {
        String name = entry.name();
        if (entry.docstatus() != DocStatus.SUBMITTED.value()) {
            throw new ValidationError("Si possono annullare solo i movimenti confermati");
        }
        repository.setDocstatus(name, DocStatus.CANCELLED.value());
        ledger.cancel(StockLedger.STOCK_ENTRY, name);
        afterLedger(entry);
        return get(name);
    }

    /** Si eliminano solo bozze e movimenti annullati. */
    @Transactional
    public void delete(String name) {
        StockEntry entry = get(name);
        if (entry.docstatus() == DocStatus.SUBMITTED.value()) {
            throw new ValidationError("Un movimento confermato non si elimina: prima va annullato");
        }
        if (StockEntry.MANUFACTURE.equals(entry.purpose())) {
            throw new ValidationError("Un movimento di produzione resta nello storico dell'ordine");
        }
        repository.purchaseReceiptOf(name).ifPresent(pr -> {
            throw new ValidationError("Il movimento del ricevimento " + pr + " resta nello storico del ricevimento");
        });
        repository.salesDocumentOf(name).ifPresent(doc -> {
            throw new ValidationError("Il movimento resta nello storico del documento di vendita " + doc);
        });
        repository.delete(name);
    }

    // =====================================================================
    // validate
    // =====================================================================

    private StockEntry validate(String name, StockEntry.Form form, Posting posting, DocStatus status, String owner) {
        String purpose = form.purpose();
        if (!StockEntry.PURPOSES.contains(purpose)) {
            throw new ValidationError("Tipo di movimento non valido: " + purpose);
        }
        if (form.items() == null || form.items().isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        String from = blankToNull(form.fromWarehouse());
        String to = blankToNull(form.toWarehouse());
        if (MATERIAL_RECEIPT.equals(purpose)) from = null;
        if (MATERIAL_ISSUE.equals(purpose)) to = null;
        boolean manufacture = StockEntry.MANUFACTURE.equals(purpose);
        if (manufacture) {
            // ogni riga dice da sola se esce (componente) o entra (prodotto finito)
            from = null;
            to = null;
            long finished = form.items().stream().filter(r -> blankToNull(r.tWarehouse()) != null).count();
            if (finished != 1) {
                throw new ValidationError("Un movimento di produzione ha un solo prodotto finito");
            }
        }

        List<StockEntry.Detail> details = new ArrayList<>();
        List<StockEntry.Detail> previous = repository.details(name);
        int rowNumber = 1;
        for (StockEntry.Row row : form.items()) {
            // una riga può diventarne più di una (lotti scelti in automatico)
            for (StockEntry.Detail d : validateRow(rowNumber++, row, purpose, from, to, posting, name)) {
                int idx = details.size() + 1;
                UUID detailName = idx <= previous.size() ? previous.get(idx - 1).name() : UUID.randomUUID();
                details.add(new StockEntry.Detail(detailName, idx, d.itemCode(), d.itemName(), d.sWarehouse(),
                        d.tWarehouse(), d.qty(), d.uom(), d.stockUom(), d.conversionFactor(), d.transferQty(),
                        d.basicRate(), d.basicAmount(), d.valuationRate(), d.amount(), d.allowZeroValuationRate(),
                        d.barcode(), d.batchNo(), d.expiryDate(), d.serialNo()));
            }
        }

        double in = 0;
        double out = 0;
        double total = 0;
        for (StockEntry.Detail d : details) {
            if (d.tWarehouse() != null) in += d.amount();
            if (d.sWarehouse() != null) out += d.amount();
            total += d.amount();
        }
        in = flt(in, CURRENCY_PRECISION);
        out = flt(out, CURRENCY_PRECISION);
        return new StockEntry(name, purpose, purpose, posting.date(), posting.time(), form.setPostingTime(), from, to,
                blankToNull(form.remarks()), in, out, flt(in - out, CURRENCY_PRECISION), flt(total, CURRENCY_PRECISION),
                status.value(), owner, details);
    }

    private List<StockEntry.Detail> validateRow(int idx, StockEntry.Row row, String purpose, String from,
                                                String to, Posting posting, String voucherNo) {
        String where = "Riga " + idx + ": ";

        // l'articolo si può indicare con il codice a barre (scan_barcode)
        String itemCode = blankToNull(row.itemCode());
        String uom = blankToNull(row.uom());
        String barcode = blankToNull(row.barcode());
        if (itemCode == null && barcode != null) {
            var match = items.findByBarcode(barcode)
                    .orElseThrow(() -> new ValidationError(where + "nessun articolo con il codice a barre " + barcode));
            itemCode = match.itemCode();
            if (uom == null) uom = match.uom();
        }
        if (itemCode == null) {
            throw new ValidationError(where + "manca l'articolo");
        }

        // before_validate: i magazzini della testata valgono per le righe che non li hanno
        String s = blankToNull(row.sWarehouse()) != null ? row.sWarehouse() : from;
        String t = blankToNull(row.tWarehouse()) != null ? row.tWarehouse() : to;
        if (MATERIAL_RECEIPT.equals(purpose)) s = null;
        if (MATERIAL_ISSUE.equals(purpose)) t = null;
        // validate_warehouse
        if (MATERIAL_RECEIPT.equals(purpose) && t == null) {
            throw new ValidationError(where + "indica il magazzino in cui entra la merce");
        }
        if (MATERIAL_ISSUE.equals(purpose) && s == null) {
            throw new ValidationError(where + "indica il magazzino da cui esce la merce");
        }
        if (StockEntry.MANUFACTURE.equals(purpose) && (s == null) == (t == null)) {
            throw new ValidationError(where + "un componente esce da un magazzino, il prodotto finito entra in uno");
        }
        if (MATERIAL_TRANSFER.equals(purpose)) {
            if (s == null || t == null) {
                throw new ValidationError(where + "indica il magazzino di partenza e quello di arrivo");
            }
            if (s.equals(t)) {
                throw new ValidationError(where + "il magazzino di partenza e quello di arrivo sono uguali");
            }
        }
        if (s != null) warehouses.validateForTransaction(s);
        if (t != null) warehouses.validateForTransaction(t);

        // validate_item / validate_and_update_item_details
        String code = itemCode;
        Item item = items.find(code).orElseThrow(() -> new ValidationError(where + "l'articolo " + code + " non esiste"));
        if (Boolean.TRUE.equals(item.disabled())) {
            throw new ValidationError(where + "l'articolo " + code + " è disattivato");
        }
        if (!item.stockItem()) {
            throw new ValidationError(where + code + " non è un articolo di magazzino");
        }
        if (item.template()) {
            throw new ValidationError(where + code + " è un modello: scegli una delle sue varianti");
        }
        double qty = row.qty() == null ? 0 : row.qty();
        if (qty < 0) {
            throw new ValidationError(where + "la quantità non può essere negativa");
        }
        if (uom == null) uom = item.stockUom();
        var uomInfo = setup.requireEnabledUom(uom);
        double conversionFactor;
        if (uom.equals(item.stockUom())) {
            conversionFactor = 1;
        } else {
            String u = uom;
            conversionFactor = items.conversionFactor(code, uom)
                    .orElseThrow(() -> new ValidationError(where + "l'unità " + u + " non è tra quelle di " + code));
        }

        // set_transfer_qty
        if (qty == 0) {
            throw new ValidationError(where + "la quantità non può essere zero");
        }
        double transferQty = flt(qty * conversionFactor, QTY_PRECISION);
        if (transferQty == 0) {
            throw new ValidationError(where + "la quantità in unità di magazzino è zero");
        }

        // validate_uom_is_integer
        if (uomInfo.mustBeWholeNumber() && qty != Math.rint(qty)) {
            throw new ValidationError(where + "la quantità di " + code + " in " + uom + " deve essere un numero intero");
        }
        if (setup.requireEnabledUom(item.stockUom()).mustBeWholeNumber() && transferQty != Math.rint(transferQty)) {
            throw new ValidationError(where + "la quantità di " + code + " in " + item.stockUom() + " deve essere un numero intero");
        }

        // ---- lotti e numeri di serie (validate_serialized_batch, set_batch_nos) ----
        String batch = blankToNull(row.batchNo());
        LocalDate expiry = row.expiryDate();
        List<String> serialList = SerialNoService.parse(row.serialNo());
        if (!item.batched()) {
            if (batch != null) {
                throw new ValidationError(where + code + " non è gestito a lotti");
            }
            expiry = null;
        }
        if (!item.serialized() && !serialList.isEmpty()) {
            throw new ValidationError(where + code + " non ha numeri di serie");
        }
        if (item.serialized()) {
            if (transferQty != Math.rint(transferQty)) {
                throw new ValidationError(where + "con i numeri di serie la quantità è un numero intero di pezzi");
            }
            if (!serialList.isEmpty() && serialList.size() != (int) transferQty) {
                throw new ValidationError(where + "hai indicato " + serialList.size() + " numeri di serie per "
                        + (long) transferQty + " pezzi di " + code);
            }
            if (serialList.isEmpty() && s != null) {
                throw new ValidationError(where + "indica i numeri di serie dei pezzi di " + code + " che escono");
            }
            if (serialList.isEmpty() && (item.serialNoSeries() == null || item.serialNoSeries().isBlank())) {
                throw new ValidationError(where + "indica i numeri di serie dei pezzi di " + code);
            }
            serials.validateBelongTo(code, serialList);
        }
        if (item.batched() && batch != null) {
            var existing = batches.find(batch);
            if (existing.isPresent()) {
                if (!existing.get().item().equals(code)) {
                    throw new ValidationError(where + "il lotto " + batch + " è di un altro articolo ("
                            + existing.get().itemName() + ")");
                }
                if (existing.get().disabled()) {
                    throw new ValidationError(where + "il lotto " + batch + " è disattivato");
                }
                expiry = existing.get().expiryDate();
            } else {
                if (s != null) {
                    throw new ValidationError(where + "il lotto " + batch + " di " + code + " non esiste");
                }
                requireExpiry(where, item, expiry);
            }
        } else if (item.batched() && s == null) {
            if (!Boolean.TRUE.equals(item.createNewBatch())) {
                throw new ValidationError(where + "indica il lotto di " + code);
            }
            requireExpiry(where, item, expiry);
        } else if (item.batched()) {
            // get_auto_batch_nos (FEFO): la riga si divide sui lotti che scadono prima
            if (!settings.get().fefo()) {
                throw new ValidationError(where + "indica il lotto di " + code);
            }
            return fefoSplit(where, item, row, s, t, transferQty, serialList, posting, voucherNo);
        }

        return List.of(detail(where, item, row, s, t, qty, uom, conversionFactor, transferQty, posting, voucherNo,
                batch, expiry, SerialNoService.join(serialList)));
    }

    /** Lotto nuovo senza scadenza: va indicata, a meno che non si calcoli dalla durata del prodotto. */
    private static void requireExpiry(String where, Item item, LocalDate expiry) {
        if (Boolean.TRUE.equals(item.hasExpiryDate()) && expiry == null && item.shelfLifeInDays() == null) {
            throw new ValidationError(where + "indica la scadenza del lotto di " + item.itemCode());
        }
    }

    /**
     * Uscita senza lotto: si prende dai lotti disponibili a quel momento, prima quello che
     * scade prima. Con i numeri di serie il lotto è quello in cui è entrato ogni pezzo.
     */
    private List<StockEntry.Detail> fefoSplit(String where, Item item, StockEntry.Row row, String s, String t,
                                              double transferQty, List<String> serialList, Posting posting,
                                              String voucherNo) {
        String code = item.itemCode();
        Map<String, List<String>> serialsByBatch = new LinkedHashMap<>();
        if (item.serialized()) {
            for (String sn : serialList) {
                String b = serials.find(sn).map(SerialNoService.SerialNo::batchNo).orElse(null);
                if (b == null) {
                    throw new ValidationError(where + "il numero di serie " + sn + " non ha un lotto in " + s);
                }
                serialsByBatch.computeIfAbsent(b, k -> new ArrayList<>()).add(sn);
            }
        }
        List<StockEntry.Detail> result = new ArrayList<>();
        if (!serialsByBatch.isEmpty()) {
            for (var e : serialsByBatch.entrySet()) {
                result.add(detail(where, item, row, s, t, e.getValue().size(), item.stockUom(), 1, e.getValue().size(),
                        posting, voucherNo, e.getKey(), null, SerialNoService.join(e.getValue())));
            }
            return result;
        }
        double remaining = transferQty;
        for (BatchService.BatchStock b : batches.availableFefo(code, s, posting.datetime())) {
            if (remaining <= 0) break;
            double take = flt(Math.min(remaining, b.qty()), QTY_PRECISION);
            if (take <= 0) continue;
            if (take == transferQty) {
                // un solo lotto basta: la riga resta com'era (unità comprese)
                double qty = row.qty() == null ? 0 : row.qty();
                return List.of(detail(where, item, row, s, t, qty, blankToNull(row.uom()) == null ? item.stockUom() : row.uom(),
                        transferQty / qty, transferQty, posting, voucherNo, b.batchNo(), b.expiryDate(), null));
            }
            result.add(detail(where, item, row, s, t, take, item.stockUom(), 1, take, posting, voucherNo, b.batchNo(),
                    b.expiryDate(), null));
            remaining = flt(remaining - take, QTY_PRECISION);
        }
        if (remaining > 0) {
            throw new ValidationError(where + "nei lotti di " + code + " in " + s + " mancano "
                    + (remaining == Math.rint(remaining) ? String.valueOf((long) remaining) : String.valueOf(remaining))
                    + " " + item.stockUom());
        }
        return result;
    }

    /** calculate_rate_and_amount per una riga già controllata. */
    private StockEntry.Detail detail(String where, Item item, StockEntry.Row row, String s, String t, double qty,
                                     String uom, double conversionFactor, double transferQty, Posting posting,
                                     String voucherNo, String batch, LocalDate expiry, String serialText) {
        String code = item.itemCode();
        boolean allowZero = Boolean.TRUE.equals(row.allowZeroValuationRate());
        double basicRate;
        if (s != null) {
            // set_rate_for_outgoing_items: il costo a cui uscirebbe adesso
            basicRate = ledger.outgoingRate(code, s, transferQty, posting.datetime(), StockLedger.STOCK_ENTRY, voucherNo);
        } else {
            // _set_incoming_item_rate: quello indicato, altrimenti l'ultimo costo noto
            basicRate = row.basicRate() == null ? 0 : row.basicRate();
            if (basicRate < 0) {
                throw new ValidationError(where + "il costo non può essere negativo");
            }
            if (allowZero) {
                basicRate = 0;
            } else if (basicRate == 0) {
                basicRate = ledger.valuationRate(code, t, StockLedger.STOCK_ENTRY, voucherNo, posting.datetime(), null);
            }
        }
        double basicAmount = flt(transferQty * basicRate, CURRENCY_PRECISION);
        return new StockEntry.Detail(null, 0, code, item.itemName(), s, t, qty, uom, item.stockUom(),
                conversionFactor, transferQty, basicRate, basicAmount, basicRate, basicAmount, allowZero,
                blankToNull(row.barcode()), batch, expiry, serialText);
    }

    /**
     * {@code make_batches} e numeri di serie automatici, alla conferma: i lotti nuovi si creano
     * (con il codice indicato o dalla serie dell'articolo), i pezzi senza numero lo ricevono.
     */
    private StockEntry resolveTracking(StockEntry entry) {
        List<StockEntry.Detail> details = new ArrayList<>();
        for (StockEntry.Detail d : entry.items()) {
            Item item = items.find(d.itemCode()).orElseThrow();
            String batch = d.batchNo();
            String serialText = d.serialNo();
            boolean inward = d.sWarehouse() == null;
            if (item.batched() && inward && (batch == null || batches.find(batch).isEmpty())) {
                batch = batches.create(item.itemCode(), batch, null, d.expiryDate(), StockLedger.STOCK_ENTRY,
                        entry.name()).name();
            }
            if (item.serialized() && inward && SerialNoService.parse(serialText).isEmpty()) {
                serialText = SerialNoService.join(serials.generate(item.itemCode(), (int) d.transferQty()));
            }
            details.add(d.withTracking(batch, serialText));
        }
        return new StockEntry(entry.name(), entry.stockEntryType(), entry.purpose(), entry.postingDate(),
                entry.postingTime(), entry.setPostingTime(), entry.fromWarehouse(), entry.toWarehouse(), entry.remarks(),
                entry.totalIncomingValue(), entry.totalOutgoingValue(), entry.valueDifference(), entry.totalAmount(),
                entry.docstatus(), entry.owner(), details);
    }

    /** Dopo conferma o annullamento: nessun lotto sotto zero, ogni numero di serie al suo posto. */
    private void afterLedger(StockEntry entry) {
        Set<BatchService.BatchWarehouse> touched = new LinkedHashSet<>();
        Set<String> serialNos = new LinkedHashSet<>();
        for (StockEntry.Detail d : entry.items()) {
            if (d.batchNo() != null) {
                if (d.sWarehouse() != null) touched.add(new BatchService.BatchWarehouse(d.batchNo(), d.sWarehouse()));
                if (d.tWarehouse() != null) touched.add(new BatchService.BatchWarehouse(d.batchNo(), d.tWarehouse()));
            }
            serialNos.addAll(SerialNoService.parse(d.serialNo()));
        }
        batches.validateBalances(touched);
        serials.refresh(serialNos);
    }

    // =====================================================================
    // update_stock_ledger
    // =====================================================================

    /** Prima le uscite (magazzino di origine), poi le entrate: l'entrata di un trasferimento usa il costo dell'uscita. */
    private List<StockLedgerEntry> slEntries(StockEntry entry) {
        List<StockLedgerEntry> out = new ArrayList<>();
        List<StockLedgerEntry> in = new ArrayList<>();
        for (StockEntry.Detail d : entry.items()) {
            if (d.sWarehouse() != null) {
                StockLedgerEntry sle = sle(entry, d, d.sWarehouse());
                sle.actualQty = -d.transferQty();
                sle.incomingRate = 0;
                out.add(sle);
            }
            if (d.tWarehouse() != null) {
                StockLedgerEntry sle = sle(entry, d, d.tWarehouse());
                sle.actualQty = d.transferQty();
                sle.incomingRate = d.valuationRate();
                // gamba in entrata di un trasferimento, o prodotto finito: il costo lo calcola il registro
                sle.recalculateRate = d.sWarehouse() != null || StockEntry.MANUFACTURE.equals(entry.purpose());
                in.add(sle);
            }
        }
        out.addAll(in);
        return out;
    }

    private static StockLedgerEntry sle(StockEntry entry, StockEntry.Detail d, String warehouse) {
        StockLedgerEntry sle = new StockLedgerEntry();
        sle.itemCode = d.itemCode();
        sle.warehouse = warehouse;
        sle.postingDate = entry.postingDate();
        sle.postingTime = entry.postingTime();
        sle.voucherType = StockLedger.STOCK_ENTRY;
        sle.voucherNo = entry.name();
        sle.voucherDetailNo = d.name();
        sle.stockUom = d.stockUom();
        sle.batchNo = d.batchNo();
        List<String> serialList = SerialNoService.parse(d.serialNo());
        sle.serialNos = serialList.isEmpty() ? null : serialList;
        return sle;
    }

    // ---------- comuni ----------

    private static void requireDraft(StockEntry entry) {
        if (entry.docstatus() != DocStatus.DRAFT.value()) {
            throw new ValidationError("Il movimento " + entry.name() + " non è più una bozza: non si può modificare");
        }
    }

    private static StockEntry.Form toForm(StockEntry e) {
        List<StockEntry.Row> rows = e.items().stream()
                .map(d -> new StockEntry.Row(d.itemCode(), d.barcode(), d.sWarehouse(), d.tWarehouse(), d.qty(), d.uom(),
                        d.sWarehouse() == null ? d.basicRate() : null, d.allowZeroValuationRate(), d.batchNo(),
                        d.expiryDate(), d.serialNo()))
                .toList();
        return new StockEntry.Form(e.purpose(), e.setPostingTime(), e.postingDate(), e.postingTime(), e.fromWarehouse(),
                e.toWarehouse(), e.remarks(), rows);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
