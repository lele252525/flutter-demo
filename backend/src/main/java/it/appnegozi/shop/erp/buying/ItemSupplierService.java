/*
 * Ispirato a ERPNext (erpnext/stock/doctype/item_supplier; erpnext/stock/get_item_details.py:
 * get_price_list_rate, get_last_purchase_details; erpnext/buying/utils.py: update_last_purchase_rate).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: prezzo concordato, quantità minima e giorni di consegna sulla riga del fornitore.
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Da chi si compra un articolo, con quale codice, a che prezzo e in quanto tempo arriva. */
@Service
public class ItemSupplierService {

    /** Una riga "articolo del fornitore". {@code price} è per unità {@code uom} (vuota = di magazzino). */
    public record ItemSupplier(UUID name, String itemCode, String itemName, String stockUom, String supplier,
                               String supplierName, String supplierPartNo, String uom, Double price,
                               double minOrderQty, Integer leadTimeDays, boolean isDefault, Double lastPurchaseRate,
                               LocalDate lastPurchaseDate) {
    }

    public record Form(String itemCode, String supplier, String supplierPartNo, String uom, Double price,
                       Double minOrderQty, Integer leadTimeDays, Boolean isDefault) {
    }

    /**
     * Proposta di prezzo e consegna per una riga d'acquisto. {@code rate}: per unità {@code uom};
     * {@code source}: da dove viene il prezzo (per spiegarlo a chi compila).
     */
    public record Quote(double rate, String uom, double conversionFactor, String supplierPartNo, int leadTimeDays,
                        double minOrderQty, String source) {
    }

    private static final String SELECT = """
            select s.name, s.item_code, i.item_name, i.stock_uom, s.supplier, f.supplier_name, s.supplier_part_no, s.uom,
                   s.price::float8 as price, s.min_order_qty::float8 as min_order_qty, s.lead_time_days, s.is_default,
                   s.last_purchase_rate::float8 as last_purchase_rate, s.last_purchase_date
            from item_supplier s join item i on i.name = s.item_code join supplier f on f.name = s.supplier""";

    private final JdbcClient jdbc;
    private final ItemRepository items;
    private final SupplierService suppliers;

    public ItemSupplierService(JdbcClient jdbc, ItemRepository items, SupplierService suppliers) {
        this.jdbc = jdbc;
        this.items = items;
        this.suppliers = suppliers;
    }

    public List<ItemSupplier> forItem(String itemCode) {
        return jdbc.sql(SELECT + " where s.item_code = :i order by s.is_default desc, lower(f.supplier_name)")
                .param("i", itemCode).query(ItemSupplier.class).list();
    }

    public List<ItemSupplier> forSupplier(String supplier) {
        return jdbc.sql(SELECT + " where s.supplier = :s order by lower(i.item_name), s.item_code")
                .param("s", supplier).query(ItemSupplier.class).list();
    }

    public Optional<ItemSupplier> find(String itemCode, String supplier) {
        return jdbc.sql(SELECT + " where s.item_code = :i and s.supplier = :s")
                .param("i", itemCode).param("s", supplier).query(ItemSupplier.class).optional();
    }

    /** Il fornitore abituale dell'articolo, se c'è. */
    public Optional<String> defaultSupplier(String itemCode) {
        return jdbc.sql("select supplier from item_supplier where item_code = :i and is_default")
                .param("i", itemCode).query(String.class).optional();
    }

    /** Nuova riga o modifica di quella dello stesso fornitore. */
    @Transactional
    public ItemSupplier save(Form f) {
        if (f.itemCode() == null || f.itemCode().isBlank()) {
            throw new ValidationError("Indica l'articolo");
        }
        String item = f.itemCode().strip();
        var it = items.find(item).orElseThrow(() -> new ValidationError("L'articolo " + item + " non esiste"));
        String supplier = suppliers.requireActive(f.supplier()).name();
        String uom = f.uom() == null || f.uom().isBlank() || f.uom().equals(it.stockUom()) ? null : f.uom().strip();
        if (uom != null && items.conversionFactor(item, uom).isEmpty()) {
            throw new ValidationError("L'unità " + uom + " non è tra quelle di " + item);
        }
        if (f.price() != null && f.price() < 0) {
            throw new ValidationError("Il prezzo non può essere negativo");
        }
        double min = f.minOrderQty() == null ? 0 : f.minOrderQty();
        if (min < 0) {
            throw new ValidationError("La quantità minima non può essere negativa");
        }
        if (f.leadTimeDays() != null && (f.leadTimeDays() < 0 || f.leadTimeDays() > 365)) {
            throw new ValidationError("I giorni di consegna vanno da 0 a 365");
        }
        boolean isDefault = Boolean.TRUE.equals(f.isDefault()) || defaultSupplier(item).isEmpty();
        if (isDefault) {
            jdbc.sql("update item_supplier set is_default = false where item_code = :i and supplier <> :s")
                    .param("i", item).param("s", supplier).update();
        }
        String partNo = f.supplierPartNo() == null || f.supplierPartNo().isBlank() ? null : f.supplierPartNo().strip();
        jdbc.sql("""
                        insert into item_supplier (item_code, supplier, supplier_part_no, uom, price, min_order_qty,
                                                   lead_time_days, is_default)
                        values (:i, :s, :p, :u, :price, :min, :lead, :d)
                        on conflict (item_code, supplier) do update set supplier_part_no = :p, uom = :u, price = :price,
                            min_order_qty = :min, lead_time_days = :lead, is_default = :d""")
                .param("i", item).param("s", supplier).param("p", partNo).param("u", uom).param("price", f.price())
                .param("min", min).param("lead", f.leadTimeDays()).param("d", isDefault).update();
        return find(item, supplier).orElseThrow();
    }

    @Transactional
    public void delete(String itemCode, String supplier) {
        jdbc.sql("delete from item_supplier where item_code = :i and supplier = :s")
                .param("i", itemCode).param("s", supplier).update();
    }

    /**
     * Prezzo e consegna proposti per una riga d'acquisto, come {@code get_item_details}: prima il
     * prezzo concordato con il fornitore, poi il "Listino acquisto", poi l'ultimo prezzo pagato a
     * quel fornitore, infine il costo d'acquisto dell'articolo.
     */
    public Quote quote(String itemCode, String supplier, String requestedUom) {
        var item = items.find(itemCode).orElseThrow(() -> new ValidationError("L'articolo " + itemCode + " non esiste"));
        Optional<ItemSupplier> row = supplier == null ? Optional.empty() : find(itemCode, supplier);
        String uom = requestedUom != null && !requestedUom.isBlank() ? requestedUom
                : row.map(ItemSupplier::uom).orElse(null);
        if (uom == null) uom = item.stockUom();
        double cf = cf(itemCode, item.stockUom(), uom);

        String partNo = row.map(ItemSupplier::supplierPartNo).orElse(null);
        Integer rowLead = row.map(ItemSupplier::leadTimeDays).orElse(null);
        int lead = rowLead != null ? rowLead
                : supplier == null ? zero(item.leadTimeDays())
                : suppliers.find(supplier).map(s -> s.leadTimeDays() > 0 ? s.leadTimeDays() : zero(item.leadTimeDays()))
                .orElse(zero(item.leadTimeDays()));
        double min = row.map(ItemSupplier::minOrderQty).filter(m -> m > 0).orElse(item.minOrderQty() == null ? 0 : item.minOrderQty());

        if (row.isPresent() && row.get().price() != null) {
            double perStock = row.get().price() / cf(itemCode, item.stockUom(), row.get().uom());
            return new Quote(Money.rate(perStock * cf), uom, cf, partNo, lead, min, "prezzo concordato con il fornitore");
        }
        Optional<Double> listed = listPrice(itemCode, uom, item.stockUom());
        if (listed.isPresent()) {
            return new Quote(Money.rate(listed.get()), uom, cf, partNo, lead, min, "Listino acquisto");
        }
        if (row.isPresent() && row.get().lastPurchaseRate() != null) {
            return new Quote(Money.rate(row.get().lastPurchaseRate() * cf), uom, cf, partNo, lead, min,
                    "ultimo prezzo pagato a questo fornitore");
        }
        double cost = item.valuationRate() == null ? 0 : item.valuationRate();
        return new Quote(Money.rate(cost * cf), uom, cf, partNo, lead, min,
                cost > 0 ? "costo d'acquisto dell'articolo" : "nessun prezzo noto");
    }

    /** Prezzo nel listino d'acquisto valido oggi: quello dell'unità, altrimenti quello per unità di magazzino. */
    private Optional<Double> listPrice(String itemCode, String uom, String stockUom) {
        List<Object[]> rows = jdbc.sql("""
                        select p.uom, p.price_list_rate::float8 from item_price p join price_list l on l.name = p.price_list
                        where p.item_code = :i and l.buying and l.enabled
                          and (p.valid_from is null or p.valid_from <= current_date)
                          and (p.valid_upto is null or p.valid_upto >= current_date)
                        order by (l.name = 'Listino acquisto') desc, p.valid_from desc nulls last""")
                .param("i", itemCode).query((rs, n) -> new Object[]{rs.getString(1), rs.getDouble(2)}).list();
        for (Object[] r : rows) {
            if (uom.equals(r[0])) return Optional.of((Double) r[1]);
        }
        for (Object[] r : rows) {
            String u = (String) r[0];
            if (u == null || u.equals(stockUom)) {
                return Optional.of((Double) r[1] * cf(itemCode, stockUom, uom));
            }
        }
        return Optional.empty();
    }

    /** Dopo un ricevimento: ultimo prezzo pagato (per unità di magazzino) e, se manca, fornitore abituale. */
    @Transactional
    public void recordPurchase(String itemCode, String supplier, double ratePerStockUom, LocalDate date) {
        boolean noDefault = defaultSupplier(itemCode).isEmpty();
        jdbc.sql("""
                        insert into item_supplier (item_code, supplier, last_purchase_rate, last_purchase_date, is_default)
                        values (:i, :s, :r, :d, :def)
                        on conflict (item_code, supplier) do update set
                            last_purchase_rate = case when item_supplier.last_purchase_date is null
                                                       or item_supplier.last_purchase_date <= :d then :r
                                                      else item_supplier.last_purchase_rate end,
                            last_purchase_date = greatest(coalesce(item_supplier.last_purchase_date, :d), :d)""")
                .param("i", itemCode).param("s", supplier).param("r", ratePerStockUom).param("d", date)
                .param("def", noDefault).update();
    }

    /** Fattore dell'unità rispetto a quella di magazzino (1 se è la stessa o non è indicata). */
    double cf(String itemCode, String stockUom, String uom) {
        if (uom == null || uom.equals(stockUom)) {
            return 1;
        }
        return items.conversionFactor(itemCode, uom)
                .orElseThrow(() -> new ValidationError("L'unità " + uom + " non è tra quelle di " + itemCode));
    }

    private static int zero(Integer v) {
        return v == null ? 0 : v;
    }
}
