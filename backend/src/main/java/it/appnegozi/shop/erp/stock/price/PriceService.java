/*
 * Tradotto da ERPNext (erpnext/stock/doctype/price_list/price_list.py,
 * erpnext/stock/doctype/item_price/item_price.py).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; niente prezzi per cliente/fornitore, lotto e confezione (per ora).
 */
package it.appnegozi.shop.erp.stock.price;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Listini e prezzi degli articoli. */
@Service
public class PriceService {

    public record PriceList(String name, String currency, boolean buying, boolean selling, boolean enabled,
                            boolean priceNotUomDependent) {
    }

    public record ItemPrice(UUID name, String itemCode, String priceList, String uom, double priceListRate,
                            String currency, boolean buying, boolean selling, LocalDate validFrom, LocalDate validUpto) {
    }

    private static final String PRICE_COLUMNS = """
            name, item_code, price_list, uom, price_list_rate::float8, currency, buying, selling, valid_from, valid_upto""";

    private final JdbcClient jdbc;
    private final ItemRepository items;

    public PriceService(JdbcClient jdbc, ItemRepository items) {
        this.jdbc = jdbc;
        this.items = items;
    }

    // ---------- Listini ----------

    public List<PriceList> priceLists() {
        return jdbc.sql("select name, currency, buying, selling, enabled, price_not_uom_dependent from price_list order by name")
                .query(PriceList.class).list();
    }

    public PriceList priceList(String name) {
        return jdbc.sql("select name, currency, buying, selling, enabled, price_not_uom_dependent from price_list where name = :n")
                .param("n", name).query(PriceList.class).optional()
                .orElseThrow(() -> new DocumentNotFound("Listino", name));
    }

    @Transactional
    public PriceList savePriceList(PriceList list) {
        if (list.name() == null || list.name().isBlank()) {
            throw new ValidationError("Il nome del listino è obbligatorio");
        }
        // price_list.py validate: almeno di acquisto o di vendita
        if (!list.buying() && !list.selling()) {
            throw new ValidationError("Il listino deve valere per l'acquisto, per la vendita o per entrambi");
        }
        String currency = list.currency() == null || list.currency().isBlank() ? "EUR" : list.currency().toUpperCase();
        String name = list.name().strip();
        jdbc.sql("select currency from price_list where name = :n").param("n", name).query(String.class).optional()
                .ifPresent(old -> {
                    // validate_currency_change: la valuta non cambia se ci sono già prezzi
                    if (!old.equals(currency) && count("select count(*) from item_price where price_list = :n", name) > 0) {
                        throw new ValidationError("La valuta del listino " + name + " non si può cambiare: ha già dei prezzi");
                    }
                });
        jdbc.sql("""
                        insert into price_list (name, currency, buying, selling, enabled, price_not_uom_dependent)
                        values (:n, :c, :b, :s, :e, :u)
                        on conflict (name) do update set currency = :c, buying = :b, selling = :s, enabled = :e,
                            price_not_uom_dependent = :u""")
                .param("n", name).param("c", currency).param("b", list.buying()).param("s", list.selling())
                .param("e", list.enabled()).param("u", list.priceNotUomDependent()).update();
        // on_update: i prezzi seguono acquisto/vendita e valuta del listino
        jdbc.sql("update item_price set buying = :b, selling = :s, currency = :c where price_list = :n")
                .param("b", list.buying()).param("s", list.selling()).param("c", currency).param("n", name).update();
        return priceList(name);
    }

    @Transactional
    public void deletePriceList(String name) {
        priceList(name);
        jdbc.sql("delete from item_price where price_list = :n").param("n", name).update();
        jdbc.sql("delete from price_list where name = :n").param("n", name).update();
    }

    /** Il listino di vendita predefinito: "Listino vendita" o il primo listino di vendita attivo. */
    public Optional<String> defaultSellingPriceList() {
        return jdbc.sql("select name from price_list where selling and enabled order by (name = 'Listino vendita') desc, name limit 1")
                .query(String.class).optional();
    }

    // ---------- Prezzi ----------

    public List<ItemPrice> itemPrices(String itemCode, String priceList) {
        return jdbc.sql("select " + PRICE_COLUMNS + " from item_price"
                        + " where (cast(:item as text) is null or item_code = :item)"
                        + " and (cast(:list as text) is null or price_list = :list)"
                        + " order by item_code, price_list, uom, valid_from nulls first")
                .param("item", itemCode).param("list", priceList)
                .query(ItemPrice.class).list();
    }

    /** {@code item_price.py validate} + salvataggio. {@code name} null = nuovo prezzo. */
    @Transactional
    public ItemPrice saveItemPrice(UUID name, String itemCode, String priceListName, String uom, double rate,
                                   LocalDate validFrom, LocalDate validUpto) {
        var item = items.find(itemCode).orElseThrow(() -> new DocumentNotFound("Articolo", itemCode));
        if (rate < 0) {
            throw new ValidationError("Il prezzo non può essere negativo");
        }
        // validate_item_uom: l'unità deve essere tra quelle dell'articolo
        String priceUom = uom == null || uom.isBlank() ? item.stockUom() : uom;
        if (!priceUom.equals(item.stockUom()) && items.conversionFactor(itemCode, priceUom).isEmpty()) {
            throw new ValidationError("L'unità " + priceUom + " non è tra quelle dell'articolo " + itemCode);
        }
        // validate_dates
        LocalDate from = validFrom != null ? validFrom : LocalDate.now();
        if (validUpto != null && validUpto.isBefore(from)) {
            throw new ValidationError("La data \"valido fino al\" è prima di \"valido dal\"");
        }
        // update_price_list: il listino deve esistere ed essere attivo
        PriceList list = priceList(priceListName);
        if (!list.enabled()) {
            throw new ValidationError("Il listino " + list.name() + " è disattivato");
        }
        // check_duplicates
        long duplicates = jdbc.sql("""
                        select count(*) from item_price where item_code = :item and price_list = :list
                        and coalesce(uom, '') = :uom and coalesce(valid_from, date '1900-01-01') = :from
                        and (cast(:name as uuid) is null or name <> :name)""")
                .param("item", itemCode).param("list", list.name()).param("uom", priceUom).param("from", from)
                .param("name", name).query(Long.class).single();
        if (duplicates > 0) {
            throw new ValidationError("Esiste già un prezzo di " + itemCode + " nel listino " + list.name()
                    + " per " + priceUom + " dal " + from);
        }
        UUID id = name != null ? name : UUID.randomUUID();
        jdbc.sql("""
                        insert into item_price (name, item_code, price_list, uom, price_list_rate, currency, buying, selling,
                            valid_from, valid_upto)
                        values (:id, :item, :list, :uom, :rate, :currency, :buying, :selling, :from, :upto)
                        on conflict (name) do update set item_code = :item, price_list = :list, uom = :uom,
                            price_list_rate = :rate, currency = :currency, buying = :buying, selling = :selling,
                            valid_from = :from, valid_upto = :upto""")
                .param("id", id).param("item", itemCode).param("list", list.name()).param("uom", priceUom)
                .param("rate", rate).param("currency", list.currency()).param("buying", list.buying())
                .param("selling", list.selling()).param("from", from).param("upto", validUpto).update();
        return jdbc.sql("select " + PRICE_COLUMNS + " from item_price where name = :id").param("id", id)
                .query(ItemPrice.class).single();
    }

    @Transactional
    public void deleteItemPrice(UUID name) {
        jdbc.sql("delete from item_price where name = :n").param("n", name).update();
    }

    /** Il prezzo valido oggi di un articolo in un listino, nell'unità indicata. */
    public Optional<Double> priceOf(String itemCode, String priceList, String uom, LocalDate on) {
        return jdbc.sql("""
                        select price_list_rate::float8 from item_price
                        where item_code = :item and price_list = :list and coalesce(uom, '') = :uom
                          and (valid_from is null or valid_from <= :on) and (valid_upto is null or valid_upto >= :on)
                        order by valid_from desc nulls last limit 1""")
                .param("item", itemCode).param("list", priceList).param("uom", uom).param("on", on)
                .query(Double.class).optional();
    }

    private long count(String sql, String name) {
        return jdbc.sql(sql).param("n", name).query(Long.class).single();
    }
}
