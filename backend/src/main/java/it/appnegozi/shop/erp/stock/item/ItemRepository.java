package it.appnegozi.shop.erp.stock.item;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** SQL degli articoli. */
@Repository
public class ItemRepository {

    private static final String COLUMNS = """
            item_code, item_name, item_group, stock_uom, brand, description, image, is_stock_item, disabled,
            valuation_method, valuation_rate::float8, standard_rate::float8, allow_negative_stock, default_warehouse""";

    private final JdbcClient jdbc;

    public ItemRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Riga di elenco: articolo con giacenza totale e prezzo di vendita. */
    public record ItemRow(String itemCode, String itemName, String itemGroup, String stockUom, String brand,
                          boolean disabled, boolean isStockItem, double actualQty, double stockValue,
                          double standardRate, String image) {
    }

    public List<ItemRow> search(String text, String itemGroup, boolean includeDisabled, int limit) {
        String like = text == null || text.isBlank() ? null : "%" + text.strip().toLowerCase() + "%";
        return jdbc.sql("""
                        select i.item_code, i.item_name, i.item_group, i.stock_uom, i.brand, i.disabled, i.is_stock_item,
                               coalesce(sum(b.actual_qty), 0)::float8 as actual_qty,
                               coalesce(sum(b.stock_value), 0)::float8 as stock_value,
                               i.standard_rate::float8 as standard_rate, i.image
                        from item i
                        left join bin b on b.item_code = i.name
                        where (cast(:like as text) is null
                               or lower(i.item_code) like :like or lower(i.item_name) like :like
                               or exists (select 1 from item_barcode ib where ib.parent = i.name and ib.barcode like :like))
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (:all or not i.disabled)
                        group by i.name
                        order by lower(i.item_name)
                        limit :limit""")
                .param("like", like).param("grp", itemGroup == null || itemGroup.isBlank() ? null : itemGroup)
                .param("all", includeDisabled).param("limit", limit)
                .query(ItemRow.class).list();
    }

    public Optional<Item> find(String itemCode) {
        return jdbc.sql("select " + COLUMNS + " from item where name = :code")
                .param("code", itemCode)
                .query((rs, n) -> new Item(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getString(7), rs.getBoolean(8), rs.getBoolean(9),
                        rs.getString(10), rs.getDouble(11), rs.getDouble(12), rs.getBoolean(13), rs.getString(14),
                        barcodes(itemCode), uoms(itemCode), null))
                .optional();
    }

    public List<Item.Barcode> barcodes(String itemCode) {
        return jdbc.sql("select barcode, barcode_type, uom from item_barcode where parent = :code order by idx")
                .param("code", itemCode).query(Item.Barcode.class).list();
    }

    public List<Item.UomConversion> uoms(String itemCode) {
        return jdbc.sql("select uom, conversion_factor::float8 from uom_conversion_detail where parent = :code order by idx")
                .param("code", itemCode).query(Item.UomConversion.class).list();
    }

    /** Articolo e unità di un codice a barre (per lo scanner). */
    public record BarcodeMatch(String itemCode, String uom) {
    }

    public Optional<BarcodeMatch> findByBarcode(String barcode) {
        return jdbc.sql("select parent as item_code, uom from item_barcode where barcode = :b")
                .param("b", barcode).query(BarcodeMatch.class).optional();
    }

    public Optional<String> barcodeOwner(String barcode, String exceptItem) {
        return jdbc.sql("select parent from item_barcode where barcode = :b and parent <> :item limit 1")
                .param("b", barcode).param("item", exceptItem).query(String.class).optional();
    }

    /** Fattore di conversione dell'unità per l'articolo (1 se è l'unità di magazzino). */
    public Optional<Double> conversionFactor(String itemCode, String uom) {
        return jdbc.sql("select conversion_factor::float8 from uom_conversion_detail where parent = :item and uom = :uom")
                .param("item", itemCode).param("uom", uom).query(Double.class).optional();
    }

    public void insert(Item item) {
        jdbc.sql("""
                        insert into item (name, item_code, item_name, item_group, stock_uom, brand, description, image,
                            is_stock_item, disabled, valuation_method, valuation_rate, standard_rate,
                            allow_negative_stock, default_warehouse)
                        values (:code, :code, :name, :grp, :uom, :brand, :description, :image, :stock, :disabled,
                            :method, :valuation, :standard, :negative, :warehouse)""")
                .params(params(item))
                .update();
        saveChildren(item);
    }

    public void update(Item item) {
        jdbc.sql("""
                        update item set item_name = :name, item_group = :grp, stock_uom = :uom, brand = :brand,
                            description = :description, image = :image, is_stock_item = :stock, disabled = :disabled,
                            valuation_method = :method, valuation_rate = :valuation, standard_rate = :standard,
                            allow_negative_stock = :negative, default_warehouse = :warehouse, modified = now()
                        where name = :code""")
                .params(params(item))
                .update();
        saveChildren(item);
    }

    private void saveChildren(Item item) {
        jdbc.sql("delete from item_barcode where parent = :code").param("code", item.itemCode()).update();
        int idx = 1;
        for (Item.Barcode b : item.barcodes()) {
            jdbc.sql("insert into item_barcode (parent, idx, barcode, barcode_type, uom) values (:p, :i, :b, :t, :u)")
                    .param("p", item.itemCode()).param("i", idx++).param("b", b.barcode())
                    .param("t", b.barcodeType()).param("u", b.uom()).update();
        }
        jdbc.sql("delete from uom_conversion_detail where parent = :code").param("code", item.itemCode()).update();
        idx = 1;
        for (Item.UomConversion u : item.uoms()) {
            jdbc.sql("insert into uom_conversion_detail (parent, idx, uom, conversion_factor) values (:p, :i, :u, :f)")
                    .param("p", item.itemCode()).param("i", idx++).param("u", u.uom())
                    .param("f", u.conversionFactor()).update();
        }
    }

    private static java.util.Map<String, Object> params(Item item) {
        var map = new java.util.HashMap<String, Object>();
        map.put("code", item.itemCode());
        map.put("name", item.itemName());
        map.put("grp", item.itemGroup());
        map.put("uom", item.stockUom());
        map.put("brand", item.brand());
        map.put("description", item.description());
        map.put("image", item.image());
        map.put("stock", item.stockItem());
        map.put("disabled", Boolean.TRUE.equals(item.disabled()));
        map.put("method", item.valuationMethod());
        map.put("valuation", item.valuationRate() == null ? 0.0 : item.valuationRate());
        map.put("standard", item.standardRate() == null ? 0.0 : item.standardRate());
        map.put("negative", Boolean.TRUE.equals(item.allowNegativeStock()));
        map.put("warehouse", item.defaultWarehouse());
        return map;
    }

    public boolean hasLedgerEntries(String itemCode) {
        return jdbc.sql("select exists (select 1 from stock_ledger_entry where item_code = :c and not is_cancelled)")
                .param("c", itemCode).query(Boolean.class).single();
    }

    /** L'articolo compare in qualche documento (anche in bozza)? */
    public boolean isUsedInDocuments(String itemCode) {
        return jdbc.sql("""
                        select exists (select 1 from stock_entry_detail where item_code = :c)
                            or exists (select 1 from stock_reconciliation_item where item_code = :c)
                            or exists (select 1 from stock_ledger_entry where item_code = :c)""")
                .param("c", itemCode).query(Boolean.class).single();
    }

    public void delete(String itemCode) {
        jdbc.sql("delete from item_price where item_code = :c").param("c", itemCode).update();
        jdbc.sql("delete from bin where item_code = :c").param("c", itemCode).update();
        jdbc.sql("delete from item where name = :c").param("c", itemCode).update();
    }

    public List<String> uomsUsedByPrices(String itemCode) {
        return jdbc.sql("select distinct uom from item_price where item_code = :c and uom is not null")
                .param("c", itemCode).query(String.class).list();
    }

    /** Giacenze dell'articolo per magazzino. */
    public record StockRow(String warehouse, double actualQty, double valuationRate, double stockValue) {
    }

    public List<StockRow> stock(String itemCode) {
        return jdbc.sql("""
                        select warehouse, actual_qty::float8, valuation_rate::float8, stock_value::float8
                        from bin where item_code = :c and (actual_qty <> 0 or stock_value <> 0) order by warehouse""")
                .param("c", itemCode).query(StockRow.class).list();
    }
}
