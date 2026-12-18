/*
 * Ispirato a ERPNext (erpnext/controllers/selling_controller.py: update_stock_ledger,
 * set_incoming_rate, get_item_list; erpnext/controllers/sales_and_purchase_return.py:
 * get_rate_for_return). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: lo scarico passa da un movimento di magazzino collegato al documento; il costo di
 * ogni riga (per il margine) si legge dal registro dopo la conferma.
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.entry.StockEntry;
import it.appnegozi.shop.erp.stock.entry.StockEntryService;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Movimenti di magazzino dei DDT e delle fatture accompagnatorie. */
@Component
public class SalesStock {

    /**
     * Riga da muovere, nell'unità di magazzino. {@code rate}: per i resi, il costo con cui la
     * merce rientra (quello dell'uscita originale).
     */
    public record Line(UUID row, int idx, String itemCode, String warehouse, double stockQty, String batchNo,
                       String serialNo, double rate) {
    }

    /**
     * Esito per riga: costo per unità di magazzino, lotto (se uno solo), dettaglio dei lotti
     * scelti in automatico ("L1=3;L2=2"), numeri di serie.
     */
    public record Result(UUID row, double incomingRate, String batchNo, String batchDetail, String serialNo) {
    }

    public record Outcome(String stockEntry, List<Result> rows, double totalCost) {
    }

    private final StockEntryService entries;
    private final ItemRepository items;
    private final JdbcClient jdbc;
    private final Clock clock;

    public SalesStock(StockEntryService entries, ItemRepository items, JdbcClient jdbc, Clock clock) {
        this.entries = entries;
        this.items = items;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Solo gli articoli tenuti a magazzino si muovono (non i servizi). */
    public boolean isStockItem(String itemCode) {
        return items.find(itemCode).map(Item::isStockItem).map(Boolean.TRUE::equals).orElse(false);
    }

    /**
     * Scarico ({@code inward} falso) o carico di un reso. Il movimento è collegato al DDT
     * oppure alla fattura. Senza righe di magazzino non crea niente.
     */
    public Outcome move(List<Line> lines, boolean inward, LocalDate date, String remarks, String deliveryNote,
                        String salesInvoice, String owner) {
        List<Line> stock = lines.stream().filter(l -> isStockItem(l.itemCode())).toList();
        if (stock.isEmpty()) {
            return new Outcome(null, lines.stream().map(l -> new Result(l.row(), 0, l.batchNo(), null, l.serialNo()))
                    .toList(), 0);
        }
        List<StockEntry.Row> rows = new ArrayList<>();
        for (Line l : stock) {
            Item item = items.find(l.itemCode()).orElseThrow();
            rows.add(new StockEntry.Row(l.itemCode(), null, inward ? null : l.warehouse(), inward ? l.warehouse() : null,
                    l.stockQty(), item.stockUom(), inward ? l.rate() : null, inward && l.rate() == 0, l.batchNo(), null,
                    l.serialNo()));
        }
        boolean today = date.equals(LocalDate.now(clock));
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationError("La merce non può muoversi in una data futura: emetti il documento il giorno "
                    + "della spedizione");
        }
        StockEntry.Form form = new StockEntry.Form(inward ? StockEntry.MATERIAL_RECEIPT : StockEntry.MATERIAL_ISSUE,
                !today, date, today ? null : LocalTime.NOON, null, null, remarks, rows);
        StockEntry entry = entries.createForSalesDocument(form, deliveryNote, salesInvoice, owner);

        // I dettagli seguono l'ordine delle righe; un'uscita senza lotto può dividersi su più lotti (FEFO).
        List<StockEntry.Detail> details = entry.items();
        Map<UUID, Result> byRow = new LinkedHashMap<>();
        double totalCost = 0;
        int k = 0;
        for (Line l : stock) {
            double need = l.stockQty();
            double value = 0;
            Map<String, Double> batches = new LinkedHashMap<>();
            List<String> serials = new ArrayList<>();
            while (need > 1e-9 && k < details.size()) {
                StockEntry.Detail d = details.get(k++);
                if (!d.itemCode().equals(l.itemCode())) {
                    throw new IllegalStateException("Dettagli del movimento " + entry.name() + " non allineati alle righe");
                }
                need -= d.transferQty();
                value += Math.abs(ledgerValue(entry.name(), d.name()));
                if (d.batchNo() != null) batches.merge(d.batchNo(), d.transferQty(), Double::sum);
                if (d.serialNo() != null && !d.serialNo().isBlank()) serials.add(d.serialNo().strip());
            }
            double rate = l.stockQty() == 0 ? 0 : Money.rate(value / l.stockQty());
            totalCost += value;
            String batchNo = l.batchNo();
            String batchDetail = null;
            if (batchNo == null && !batches.isEmpty()) {
                if (batches.size() == 1) {
                    batchDetail = batches.keySet().iterator().next() + "=" + fmt(batches.values().iterator().next());
                } else {
                    StringBuilder b = new StringBuilder();
                    batches.forEach((bn, q) -> b.append(b.isEmpty() ? "" : ";").append(bn).append('=').append(fmt(q)));
                    batchDetail = b.toString();
                }
            }
            String serial = serials.isEmpty() ? l.serialNo() : String.join("\n", serials);
            byRow.put(l.row(), new Result(l.row(), rate, batchNo, batchDetail, serial));
        }
        List<Result> out = new ArrayList<>();
        for (Line l : lines) {
            out.add(byRow.getOrDefault(l.row(), new Result(l.row(), 0, l.batchNo(), null, l.serialNo())));
        }
        return new Outcome(entry.name(), out, Money.eur(totalCost));
    }

    /** Storno del movimento del documento riaperto o annullato. */
    public void reverse(String stockEntry) {
        if (stockEntry != null) {
            entries.cancelForSalesDocument(stockEntry);
        }
    }

    /** Lotti scelti in automatico: "L1=3;L2=2" → {L1: 3, L2: 2}. */
    public static Map<String, Double> parseBatches(String detail) {
        Map<String, Double> map = new LinkedHashMap<>();
        if (detail == null || detail.isBlank()) return map;
        for (String part : detail.split(";")) {
            int eq = part.lastIndexOf('=');
            if (eq > 0) map.put(part.substring(0, eq), Double.parseDouble(part.substring(eq + 1)));
        }
        return map;
    }

    private double ledgerValue(String entry, UUID detail) {
        return jdbc.sql("""
                        select coalesce(sum(stock_value_difference), 0)::float8 from stock_ledger_entry
                        where voucher_type = 'Stock Entry' and voucher_no = :n and voucher_detail_no = :d
                          and not is_cancelled""")
                .param("n", entry).param("d", detail).query(Double.class).single();
    }

    private static String fmt(double q) {
        double r = Money.qty(q);
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }
}
