/*
 * Ispirato a ERPNext (erpnext/stock/get_item_details.py: get_price_list_rate, get_item_details
 * con il listino e lo sconto del cliente). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Prezzo di vendita proposto a un cliente, con lo sconto e il costo attuale (per il margine). */
@Service
public class SellingPrices {

    /**
     * {@code rate}: prezzo per unità {@code uom} prima dello sconto; {@code source}: da dove
     * viene; {@code cost}: costo medio attuale per unità {@code uom}.
     */
    public record Quote(double rate, String uom, double conversionFactor, double discountPct, String source,
                        double cost) {
    }

    private final JdbcClient jdbc;
    private final ItemRepository items;
    private final SellingSettings settings;

    public SellingPrices(JdbcClient jdbc, ItemRepository items, SellingSettings settings) {
        this.jdbc = jdbc;
        this.items = items;
        this.settings = settings;
    }

    /**
     * Prima il listino del cliente, poi quello di vendita delle impostazioni (o qualunque
     * listino di vendita), infine il prezzo di vendita dell'articolo. Lo sconto è quello del cliente.
     */
    public Quote quote(String itemCode, Customer customer, String requestedUom) {
        Item item = items.find(itemCode).orElseThrow(() -> new ValidationError("L'articolo " + itemCode + " non esiste"));
        String uom = requestedUom == null || requestedUom.isBlank() ? item.stockUom() : requestedUom.strip();
        double cf = cf(itemCode, item.stockUom(), uom);
        double discount = customer == null ? 0 : customer.discountPct();
        double cost = Money.rate(cost(itemCode, item) * cf);
        String customerList = customer == null ? null : customer.priceList();
        String defaultList = settings.get().sellingPriceList();
        for (String list : new String[]{customerList, defaultList}) {
            if (list == null) continue;
            Optional<Double> p = listPrice(itemCode, list, uom, item.stockUom(), cf);
            if (p.isPresent()) {
                return new Quote(Money.rate(p.get()), uom, cf, discount, "listino " + list, cost);
            }
        }
        Optional<Double> any = listPrice(itemCode, null, uom, item.stockUom(), cf);
        if (any.isPresent()) {
            return new Quote(Money.rate(any.get()), uom, cf, discount, "listino di vendita", cost);
        }
        double standard = item.standardRate() == null ? 0 : item.standardRate();
        return new Quote(Money.rate(standard * cf), uom, cf, discount,
                standard > 0 ? "prezzo di vendita dell'articolo" : "nessun prezzo di vendita", cost);
    }

    /** Costo medio per unità di magazzino: valore delle giacenze / quantità, altrimenti il costo dell'articolo. */
    public double cost(String itemCode, Item item) {
        Double fromBins = jdbc.sql("""
                        select case when sum(actual_qty) > 0 then (sum(stock_value) / sum(actual_qty))::float8 end
                        from bin where item_code = :i""")
                .param("i", itemCode).query(Double.class).optional().orElse(null);
        if (fromBins != null) return fromBins;
        return item.valuationRate() == null ? 0 : item.valuationRate();
    }

    private Optional<Double> listPrice(String itemCode, String list, String uom, String stockUom, double cf) {
        List<Object[]> rows = jdbc.sql("""
                        select p.uom, p.price_list_rate::float8 from item_price p join price_list l on l.name = p.price_list
                        where p.item_code = :i and l.selling and l.enabled
                          and (cast(:list as text) is null or l.name = :list)
                          and (p.valid_from is null or p.valid_from <= current_date)
                          and (p.valid_upto is null or p.valid_upto >= current_date)
                        order by p.valid_from desc nulls last""")
                .param("i", itemCode).param("list", list)
                .query((rs, n) -> new Object[]{rs.getString(1), rs.getDouble(2)}).list();
        for (Object[] r : rows) {
            if (uom.equals(r[0])) return Optional.of((Double) r[1]);
        }
        for (Object[] r : rows) {
            String u = (String) r[0];
            if (u == null || u.equals(stockUom)) return Optional.of((Double) r[1] * cf);
        }
        return Optional.empty();
    }

    /** Fattore dell'unità rispetto a quella di magazzino. */
    public double cf(String itemCode, String stockUom, String uom) {
        if (uom == null || uom.equals(stockUom)) {
            return 1;
        }
        return items.conversionFactor(itemCode, uom)
                .orElseThrow(() -> new ValidationError("L'unità " + uom + " non è tra quelle di " + itemCode));
    }
}
