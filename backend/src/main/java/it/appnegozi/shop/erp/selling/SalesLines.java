/*
 * Ispirato a ERPNext (erpnext/controllers/selling_controller.py: validate_selling_price,
 * set_qty_as_per_stock_uom; erpnext/stock/get_item_details.py).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Righe di offerte e ordini clienti: articolo (anche dal codice a barre), unità, prezzo proposto, IVA. */
@Component
public class SalesLines {

    /** Riga del modulo. Senza prezzo, sconto o IVA si usano quelli proposti. */
    public record Row(String itemCode, String barcode, Double qty, String uom, Double rate, Double discountPct,
                      Double vatRate, String vatNature, LocalDate deliveryDate, String warehouse, String remarks) {
    }

    /** Riga controllata. Quantità e prezzo nell'unità della riga. */
    public record Line(int idx, String itemCode, String itemName, double qty, String uom, String stockUom, double cf,
                       double stockQty, double rate, double discountPct, double amount, double vatRate,
                       String vatNature, String warehouse, LocalDate deliveryDate, String remarks) {
    }

    private final ItemRepository items;
    private final SellingPrices prices;
    private final SellingSettings settings;
    private final WarehouseService warehouses;

    public SalesLines(ItemRepository items, SellingPrices prices, SellingSettings settings, WarehouseService warehouses) {
        this.items = items;
        this.prices = prices;
        this.settings = settings;
        this.warehouses = warehouses;
    }

    /**
     * {@code warehouse} e {@code deliveryDate}: quelli della testata, per le righe che non li
     * indicano (nulli per le offerte).
     */
    public List<Line> validate(List<Row> input, Customer customer, String warehouse, LocalDate date,
                               LocalDate deliveryDate) {
        if (input == null || input.isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        List<Line> rows = new ArrayList<>();
        int idx = 0;
        for (Row row : input) {
            if (row == null || (blank(row.itemCode()) && blank(row.barcode()))) {
                continue;
            }
            idx++;
            rows.add(line(idx, row, customer, warehouse, date, deliveryDate));
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        return rows;
    }

    /** Una riga: articolo (anche letto dal codice a barre), unità, prezzo e sconto proposti, IVA. */
    public Line line(int idx, Row row, Customer customer, String warehouse, LocalDate date, LocalDate deliveryDate) {
        String where = "Riga " + idx + ": ";
        String code = blankToNull(row.itemCode());
        String uom = blankToNull(row.uom());
        if (code == null) {
            var match = items.findByBarcode(row.barcode().strip())
                    .orElseThrow(() -> new ValidationError(where + "nessun articolo con il codice a barre " + row.barcode()));
            code = match.itemCode();
            if (uom == null) uom = match.uom();
        } else if (items.find(code).isEmpty()) {
            // nel campo articolo si può leggere anche il codice a barre
            var match = items.findByBarcode(code);
            if (match.isPresent()) {
                code = match.get().itemCode();
                if (uom == null) uom = match.get().uom();
            }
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
        double qty = row.qty() == null ? 0 : row.qty();
        if (qty <= 0) {
            throw new ValidationError(where + "la quantità deve essere maggiore di zero");
        }
        SellingPrices.Quote q = prices.quote(code, customer, uom);
        double rate = row.rate() == null ? q.rate() : row.rate();
        if (rate < 0) {
            throw new ValidationError(where + "il prezzo non può essere negativo");
        }
        double disc = row.discountPct() == null ? q.discountPct() : row.discountPct();
        if (disc < 0 || disc > 100) {
            throw new ValidationError(where + "lo sconto va da 0 a 100 %");
        }
        double vat = row.vatRate() == null ? settings.get().defaultVatRate() : row.vatRate();
        String nature = Vat.nature(where, vat, row.vatNature());
        String wh = null;
        if (warehouse != null) {
            wh = blankToNull(row.warehouse()) == null ? warehouse : row.warehouse().strip();
            if (!wh.equals(warehouse)) warehouses.validateForTransaction(wh);
        }
        LocalDate delivery = null;
        if (deliveryDate != null) {
            delivery = row.deliveryDate() == null ? deliveryDate : row.deliveryDate();
            if (delivery.isBefore(date)) {
                throw new ValidationError(where + "la consegna non può essere prima della data dell'ordine");
            }
        }
        double stockQty = Money.qty(qty * q.conversionFactor());
        return new Line(idx, code, item.itemName(), qty, q.uom(), item.stockUom(), q.conversionFactor(), stockQty,
                Money.rate(rate), disc, Vat.amount(qty, rate, disc), vat, nature, wh, delivery, blankToNull(row.remarks()));
    }

    /** L'articolo, per chi deve controllare lotti e numeri di serie. */
    public Item item(String code) {
        return items.find(code).orElseThrow(() -> new ValidationError("L'articolo " + code + " non esiste"));
    }

    public static List<Vat.Amount> amounts(List<Line> rows) {
        return rows.stream().map(r -> new Vat.Amount(r.vatRate(), r.vatNature(), r.amount())).toList();
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }
}
