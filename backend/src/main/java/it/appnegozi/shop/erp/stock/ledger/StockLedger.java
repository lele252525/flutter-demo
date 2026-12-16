/*
 * Tradotto da ERPNext (erpnext/stock/stock_ledger.py: make_sl_entries, repost_current_voucher,
 * class update_entries_after: process_sle, get_moving_average_values, update_queue_values,
 * validate_negative_stock, raise_exceptions, update_bin, get_fallback_rate; get_valuation_rate).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java 21. Il ricalcolo delle voci successive (che ERPNext fa in parte
 * subito e in parte in coda con "Repost Item Valuation") qui avviene tutto subito, nella stessa
 * transazione del documento. Niente lotti, seriali, dimensioni, costo standard e contabilità.
 */
package it.appnegozi.shop.erp.stock.ledger;

import it.appnegozi.shop.erp.core.Flt;
import it.appnegozi.shop.erp.core.StockLock;
import it.appnegozi.shop.erp.stock.StockSettings;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.valuation.BinWiseValuation;
import it.appnegozi.shop.erp.stock.valuation.FifoValuation;
import it.appnegozi.shop.erp.stock.valuation.LifoValuation;
import it.appnegozi.shop.erp.stock.valuation.StockBin;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static it.appnegozi.shop.erp.core.Flt.CURRENCY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.QTY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;
import static it.appnegozi.shop.erp.stock.valuation.BinWiseValuation.roundOffIfNearZero;

/**
 * Il registro di magazzino. Analogia Spring: è il "servizio di dominio" che
 * tutti i documenti di magazzino chiamano alla conferma e all'annullamento,
 * come un {@code @Service} condiviso. Deve girare dentro la transazione del
 * documento: se la giacenza va sotto zero lancia {@link NegativeStockError}
 * e tutto torna indietro.
 */
@Component
public class StockLedger {

    public static final String STOCK_ENTRY = "Stock Entry";
    public static final String STOCK_RECONCILIATION = "Stock Reconciliation";

    private final StockLedgerRepository repository;
    private final StockSettingsRepository settingsRepository;
    private final StockLock lock;
    private final JsonMapper json;
    private final Map<String, VoucherRateUpdater> updaters;

    public StockLedger(StockLedgerRepository repository, StockSettingsRepository settingsRepository, StockLock lock,
                       JsonMapper json, List<VoucherRateUpdater> updaters) {
        this.repository = repository;
        this.settingsRepository = settingsRepository;
        this.lock = lock;
        this.json = json;
        this.updaters = updaters.stream().collect(Collectors.toMap(VoucherRateUpdater::voucherType, Function.identity()));
    }

    // =====================================================================
    // make_sl_entries
    // =====================================================================

    /** Alla conferma di un documento: scrive le sue voci e ricalcola da lì in avanti. */
    public void makeSlEntries(List<StockLedgerEntry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        lock.acquire();
        for (StockLedgerEntry sle : entries) {
            // le voci senza quantità si saltano, tranne gli inventari che fissano il saldo
            if (sle.actualQty == 0 && !imposesBalance(sle)) {
                continue;
            }
            var item = repository.item(sle.itemCode).orElseThrow();
            sle.stockUom = item.stockUom();
            repository.insert(sle);
            if (item.isStockItem()) {
                repost(new Point(sle.itemCode, sle.warehouse, sle.postingDatetime(), sle.creation));
            }
        }
    }

    /**
     * All'annullamento: le voci del documento smettono di contare, si scrivono le
     * voci di storno (anch'esse annullate, restano solo come traccia) e si
     * ricalcola ogni articolo/magazzino dal momento del documento.
     */
    public void cancel(String voucherType, String voucherNo) {
        lock.acquire();
        List<StockLedgerEntry> originals = repository.activeEntriesOf(voucherType, voucherNo);
        if (originals.isEmpty()) {
            return;
        }
        repository.markCancelled(voucherType, voucherNo);

        Map<String, Point> points = new LinkedHashMap<>();
        for (StockLedgerEntry original : originals.reversed()) {
            StockLedgerEntry reverse = original.copy();
            reverse.actualQty = -original.actualQty;
            double rate = original.actualQty != 0 ? Math.abs(original.stockValueDifference / original.actualQty) : 0;
            if (reverse.actualQty < 0) {
                reverse.outgoingRate = rate;
                reverse.incomingRate = 0;
            } else if (reverse.actualQty > 0) {
                reverse.incomingRate = rate;
                reverse.outgoingRate = 0;
            }
            reverse.stockValueDifference = -original.stockValueDifference;
            reverse.isCancelled = true;
            repository.insert(reverse);

            // si riparte dalla prima voce del documento per quell'articolo/magazzino
            String key = original.itemCode + "\u0000" + original.warehouse;
            points.merge(key, new Point(original.itemCode, original.warehouse, original.postingDatetime(),
                    original.creation), (a, b) -> a.creation.isBefore(b.creation) ? a : b);
        }
        for (Point point : points.values()) {
            repost(point);
        }
    }

    // =====================================================================
    // update_entries_after
    // =====================================================================

    /** Punto da cui ricalcolare: articolo, magazzino, data/ora e ordine di scrittura. */
    record Point(String itemCode, String warehouse, LocalDateTime at, OffsetDateTime creation) {
    }

    /** Il saldo che scorre voce dopo voce (in ERPNext {@code wh_data}). */
    static final class Balance {
        double qtyAfterTransaction;
        double valuationRate;
        double stockValue;
        double prevStockValue;
        List<StockBin> stockQueue = new ArrayList<>();
    }

    /** Un ricalcolo: un articolo in un magazzino, più quelli che ne dipendono (trasferimenti). */
    private void repost(Point start) {
        Deque<Point> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            repostItemWarehouse(queue.poll(), queue);
        }
    }

    private void repostItemWarehouse(Point point, Deque<Point> dependants) {
        StockSettings settings = settingsRepository.get();
        var item = repository.item(point.itemCode()).orElseThrow();
        String method = settings.valuationMethodFor(item.valuationMethod());
        boolean allowNegative = settings.allowNegativeStock() || item.allowNegativeStock();

        // saldo prima del punto: dall'ultima voce precedente, altrimenti zero
        Balance balance = new Balance();
        repository.previous(point.itemCode(), point.warehouse(), point.at(), point.creation()).ifPresent(prev -> {
            balance.qtyAfterTransaction = prev.qtyAfterTransaction;
            balance.valuationRate = prev.valuationRate;
            balance.stockValue = prev.stockValue;
            balance.stockQueue = readQueue(prev.stockQueue);
        });
        balance.prevStockValue = balance.stockValue;

        List<Shortage> negative = new ArrayList<>();
        for (StockLedgerEntry sle : repository.fromPoint(point.itemCode(), point.warehouse(), point.at(), point.creation())) {
            double oldDifference = sle.stockValueDifference;
            processSle(sle, balance, method, allowNegative, item, negative);
            // la gamba in uscita di un trasferimento è cambiata: va ricalcolata quella in entrata
            if (STOCK_ENTRY.equals(sle.voucherType) && sle.actualQty < 0 && sle.voucherDetailNo != null
                    && flt(oldDifference, CURRENCY_PRECISION) != flt(sle.stockValueDifference, CURRENCY_PRECISION)) {
                repository.transferLeg(sle.voucherDetailNo, false).ifPresent(inward ->
                        dependants.add(new Point(inward.itemCode, inward.warehouse, inward.postingDatetime(),
                                inward.creation)));
            }
        }
        raiseExceptions(negative, item.itemName());
        updateBin(point, balance, item.stockUom());
    }

    /** {@code process_sle}: applica una voce al saldo e la aggiorna. */
    private void processSle(StockLedgerEntry sle, Balance balance, String method, boolean allowNegative,
                            StockLedgerRepository.LedgerItem item, List<Shortage> negative) {
        double previousQty = balance.qtyAfterTransaction;
        double previousRate = balance.valuationRate;

        if (!allowNegative) {
            Shortage shortage = validateNegativeStock(sle, balance);
            if (shortage != null) {
                negative.add(shortage);
                balance.qtyAfterTransaction += sle.actualQty;
                return;
            }
        }

        // get_dynamic_incoming_outgoing_rate: le uscite dei movimenti le valorizza il registro
        if (STOCK_ENTRY.equals(sle.voucherType) && sle.actualQty < 0) {
            sle.outgoingRate = 0.0;
        }
        // is_inward_transfer_leg: entra allo stesso valore con cui è uscita dall'altro magazzino
        if (sle.recalculateRate && sle.actualQty > 0 && STOCK_ENTRY.equals(sle.voucherType)) {
            var outward = repository.transferLeg(sle.voucherDetailNo, true);
            if (outward.isPresent()) {
                sle.incomingRate = Math.abs(outward.get().stockValueDifference) / sle.actualQty;
            } else {
                // prodotto finito (set_basic_rate_for_finished_goods): componenti usciti + lavorazioni
                repository.manufacturedValue(sle.voucherNo).ifPresent(value ->
                        sle.incomingRate = value / sle.actualQty);
            }
        }

        if (imposesBalance(sle)) {
            // l'inventario impone il saldo contato
            balance.valuationRate = sle.valuationRate;
            balance.qtyAfterTransaction = sle.qtyAfterTransaction;
            balance.stockValue = balance.qtyAfterTransaction * balance.valuationRate;
            if (!StockSettings.MOVING_AVERAGE.equals(method)) {
                balance.stockQueue = new ArrayList<>(List.of(new StockBin(balance.qtyAfterTransaction, balance.valuationRate)));
            }
        } else if (StockSettings.MOVING_AVERAGE.equals(method)) {
            movingAverageValues(sle, balance, item);
            balance.qtyAfterTransaction += sle.actualQty;
            balance.stockValue = balance.qtyAfterTransaction * balance.valuationRate;
            if (flt(balance.qtyAfterTransaction, QTY_PRECISION) != 0) {
                balance.valuationRate = flt(balance.stockValue, CURRENCY_PRECISION)
                        / flt(balance.qtyAfterTransaction, QTY_PRECISION);
            }
        } else {
            queueValues(sle, balance, method, item);
        }

        // arrotondamenti come in ERPNext
        balance.stockValue = flt(balance.stockValue, CURRENCY_PRECISION);
        if (flt(balance.qtyAfterTransaction, QTY_PRECISION) == 0) {
            balance.stockValue = 0.0;
        }
        if (sle.actualQty < 0) {
            sle.incomingRate = 0;
        }

        double stockValueDifference = balance.stockValue - balance.prevStockValue;
        balance.prevStockValue = balance.stockValue;

        sle.qtyAfterTransaction = flt(balance.qtyAfterTransaction, QTY_PRECISION);
        sle.valuationRate = balance.valuationRate;
        sle.stockValue = balance.stockValue;
        sle.stockQueue = writeQueue(balance.stockQueue);
        sle.stockValueDifference = stockValueDifference;
        repository.updateValuation(sle);

        VoucherRateUpdater updater = updaters.get(sle.voucherType);
        if (updater != null) {
            updater.afterRepost(sle, previousQty, previousRate);
        }
    }

    /**
     * L'inventario "impone" il saldo; quello di lotti e numeri di serie invece registra la
     * differenza come un movimento normale (in ERPNext: {@code sle.batch_no or sle.serial_no}).
     */
    static boolean imposesBalance(StockLedgerEntry sle) {
        return STOCK_RECONCILIATION.equals(sle.voucherType) && sle.batchNo == null
                && (sle.serialNos == null || sle.serialNos.isEmpty());
    }

    /** {@code get_moving_average_values}: costo medio ponderato. */
    private void movingAverageValues(StockLedgerEntry sle, Balance balance, StockLedgerRepository.LedgerItem item) {
        double actualQty = sle.actualQty;
        double newStockQty = balance.qtyAfterTransaction + actualQty;
        if (newStockQty >= 0) {
            if (actualQty > 0) {
                if (balance.qtyAfterTransaction <= 0) {
                    balance.valuationRate = sle.incomingRate;
                } else {
                    double newStockValue = balance.qtyAfterTransaction * balance.valuationRate + actualQty * sle.incomingRate;
                    balance.valuationRate = newStockValue / newStockQty;
                }
            } else if (sle.outgoingRate != 0) {
                if (newStockQty != 0) {
                    double newStockValue = balance.qtyAfterTransaction * balance.valuationRate + actualQty * sle.outgoingRate;
                    // un'uscita a costo fissato (es. reso a fornitore) toglie al massimo il valore che c'è
                    balance.valuationRate = Math.max(newStockValue, 0) / newStockQty;
                } else {
                    balance.valuationRate = sle.outgoingRate;
                }
            }
        } else {
            if (balance.qtyAfterTransaction >= 0 && sle.outgoingRate != 0) {
                balance.valuationRate = sle.outgoingRate;
            }
            if (balance.valuationRate == 0 && actualQty > 0) {
                balance.valuationRate = sle.incomingRate;
            }
            // nessun costo noto: si prende da voci precedenti o dall'articolo
            if (balance.valuationRate == 0 && sle.voucherDetailNo != null
                    && !repository.allowZeroValuationRate(sle.voucherType, sle.voucherDetailNo)) {
                balance.valuationRate = fallbackRate(sle, item);
            }
        }
    }

    /** {@code update_queue_values}: FIFO o LIFO. */
    private void queueValues(StockLedgerEntry sle, Balance balance, String method, StockLedgerRepository.LedgerItem item) {
        double incomingRate = sle.incomingRate;
        double actualQty = sle.actualQty;
        double outgoingRate = sle.outgoingRate;

        balance.qtyAfterTransaction = roundOffIfNearZero(balance.qtyAfterTransaction + actualQty);

        BinWiseValuation stockQueue = StockSettings.LIFO.equals(method)
                ? new LifoValuation(balance.stockQueue)
                : new FifoValuation(balance.stockQueue);
        double prevStockValue = stockQueue.totalStockAndValue()[1];

        if (actualQty > 0) {
            stockQueue.addStock(actualQty, incomingRate);
        } else {
            stockQueue.removeStock(Math.abs(actualQty), outgoingRate, () ->
                    repository.allowZeroValuationRate(sle.voucherType, sle.voucherDetailNo) ? 0.0 : fallbackRate(sle, item),
                    false);
        }

        double[] totals = stockQueue.totalStockAndValue();
        double queueQty = totals[0];
        double queueValue = totals[1];
        double stockValueDifference = queueValue - prevStockValue;

        balance.stockQueue = stockQueue.state();
        balance.stockValue = roundOffIfNearZero(balance.stockValue + stockValueDifference);

        if (balance.stockQueue.isEmpty()) {
            double rate = incomingRate != 0 ? incomingRate : outgoingRate != 0 ? outgoingRate : balance.valuationRate;
            balance.stockQueue.add(new StockBin(0, rate));
        }
        // il valore che scorre è arrotondato ai centesimi, la coda tiene quello esatto
        if (flt(queueQty, QTY_PRECISION) != 0) {
            balance.valuationRate = queueValue / queueQty;
        }
    }

    /** Una voce che porterebbe la giacenza sotto zero e il saldo che ne risulterebbe. */
    record Shortage(StockLedgerEntry sle, double diff) {
    }

    /** {@code validate_negative_stock}: il saldo dopo la voce, se è sotto zero. */
    private static Shortage validateNegativeStock(StockLedgerEntry sle, Balance balance) {
        double diff = flt(balance.qtyAfterTransaction + sle.actualQty, QTY_PRECISION);
        return diff < 0 ? new Shortage(sle, diff) : null;
    }

    /** {@code raise_exceptions}: errore con la quantità che manca (la mancanza più grande). */
    private static void raiseExceptions(List<Shortage> shortages, String itemName) {
        if (shortages.isEmpty()) {
            return;
        }
        StockLedgerEntry first = shortages.getFirst().sle();
        double deficiency = shortages.stream().mapToDouble(Shortage::diff).min().orElse(0);
        throw new NegativeStockError(String.format(
                "Servono altre %s unità di %s in %s per completare l'operazione (%s del %s alle %s).",
                formatQty(Math.abs(deficiency)), itemName, first.warehouse, first.voucherNo,
                first.postingDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                first.postingTime.format(DateTimeFormatter.ofPattern("HH:mm"))));
    }

    private static String formatQty(double qty) {
        return qty == Math.rint(qty) ? String.valueOf((long) qty) : String.valueOf(Flt.flt(qty, QTY_PRECISION));
    }

    /** {@code update_bin}: la giacenza attuale è il saldo dopo l'ultima voce. */
    private void updateBin(Point point, Balance balance, String stockUom) {
        if (!repository.hasActiveEntries(point.itemCode(), point.warehouse())) {
            repository.saveBin(point.itemCode(), point.warehouse(), 0, 0, 0, stockUom);
            return;
        }
        repository.saveBin(point.itemCode(), point.warehouse(), flt(balance.qtyAfterTransaction, QTY_PRECISION),
                balance.valuationRate, balance.stockValue, stockUom);
    }

    // =====================================================================
    // get_valuation_rate
    // =====================================================================

    /** {@code get_fallback_rate}: un costo "di riserva" quando non ce n'è uno preciso (giacenza negativa). */
    private double fallbackRate(StockLedgerEntry sle, StockLedgerRepository.LedgerItem item) {
        return valuationRate(sle.itemCode, sle.warehouse, sle.voucherType, sle.voucherNo, sle.postingDatetime(),
                sle.creation);
    }

    /**
     * {@code get_valuation_rate}: l'ultimo costo dello stesso articolo e magazzino, poi il costo
     * dell'articolo, poi il prezzo standard, poi il listino di acquisto. Zero se non c'è nulla
     * (ERPNext dà errore solo con la contabilità di magazzino, che qui non c'è ancora).
     */
    public double valuationRate(String itemCode, String warehouse, String voucherType, String voucherNo,
                                LocalDateTime at, OffsetDateTime creation) {
        var last = repository.lastValuationRate(itemCode, warehouse, voucherType, voucherNo, at, creation);
        if (last.isPresent()) {
            return last.get();
        }
        var item = repository.item(itemCode).orElseThrow();
        if (item.valuationRate() != 0) {
            return item.valuationRate();
        }
        if (item.standardRate() != 0) {
            return item.standardRate();
        }
        return repository.buyingPricePerStockUom(itemCode, at.toLocalDate()).orElse(0.0);
    }

    /**
     * {@code get_incoming_rate} per le uscite (erpnext/stock/utils.py): a che costo uscirebbe
     * {@code qty} adesso, senza scrivere nulla. FIFO/LIFO: si simula il consumo della coda;
     * media mobile: il costo medio attuale.
     */
    public double outgoingRate(String itemCode, String warehouse, double qty, LocalDateTime at, String voucherType,
                               String voucherNo) {
        var item = repository.item(itemCode).orElseThrow();
        String method = settingsRepository.get().valuationMethodFor(item.valuationMethod());
        var previous = repository.lastOnOrBefore(itemCode, warehouse, at);
        double rate = 0;
        if (previous.isPresent()) {
            if (StockSettings.MOVING_AVERAGE.equals(method)) {
                rate = previous.get().valuationRate;
            } else {
                List<StockBin> state = readQueue(previous.get().stockQueue);
                BinWiseValuation queue = StockSettings.LIFO.equals(method) ? new LifoValuation(state) : new FifoValuation(state);
                List<StockBin> consumed = queue.removeStock(qty);
                double totalQty = consumed.stream().mapToDouble(StockBin::qty).sum();
                double totalValue = consumed.stream().mapToDouble(b -> b.qty() * b.rate()).sum();
                rate = totalQty != 0 ? totalValue / totalQty : 0;
            }
        }
        if (rate == 0) {
            rate = valuationRate(itemCode, warehouse, voucherType, voucherNo, at, null);
        }
        return rate;
    }

    /** Saldo e costo di un articolo in un magazzino a una data/ora (get_previous_sle). */
    public double[] balanceAt(String itemCode, String warehouse, LocalDateTime at) {
        return repository.lastOnOrBefore(itemCode, warehouse, at)
                .map(sle -> new double[]{sle.qtyAfterTransaction, sle.valuationRate})
                .orElse(new double[]{0, 0});
    }

    // ---------- coda in JSON ----------

    private List<StockBin> readQueue(String text) {
        List<StockBin> bins = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return bins;
        }
        for (double[] pair : json.readValue(text, double[][].class)) {
            bins.add(new StockBin(pair[0], pair[1]));
        }
        return bins;
    }

    private String writeQueue(List<StockBin> bins) {
        return json.writeValueAsString(bins.stream().map(StockBin::toArray).toList());
    }
}
