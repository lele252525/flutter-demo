package it.appnegozi.shop.erp.stock.item;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** SQL degli articoli. */
@Repository
public class ItemRepository {

    private static final String COLUMNS = """
            item_code, item_name, item_group, stock_uom, brand, description, image, is_stock_item, disabled,
            valuation_method, valuation_rate::float8, standard_rate::float8, allow_negative_stock, default_warehouse,
            has_batch_no, create_new_batch, batch_number_series, has_expiry_date, shelf_life_in_days,
            has_serial_no, serial_no_series, has_variants, variant_of,
            safety_stock::float8, lead_time_days, min_order_qty::float8, is_planning_item""";

    /** Filtri dell'elenco. */
    public enum Filter {
        /** tutti */
        ALL,
        /** quantità prevista sotto il livello di riordino (o sotto la scorta di sicurezza) */
        BELOW_REORDER,
        /** con un lotto che scade entro i giorni di avviso */
        EXPIRING,
        /** solo i modelli con varianti */
        TEMPLATES
    }

    private final JdbcClient jdbc;

    public ItemRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Riga di elenco: articolo con giacenza totale, quantità prevista, prezzo di vendita,
     * sottoscorta e prima scadenza. Per un modello le quantità sono la somma delle varianti.
     */
    public record ItemRow(String itemCode, String itemName, String itemGroup, String stockUom, String brand,
                          boolean disabled, boolean isStockItem, double actualQty, double stockValue,
                          double standardRate, String image, double projectedQty, boolean hasBatchNo,
                          boolean hasSerialNo, boolean hasVariants, String variantOf, boolean belowReorder,
                          LocalDate nextExpiry, int variantCount) {
    }

    private static final String ROW_SQL = """
            with stock as (
                select coalesce(i2.variant_of, i2.name) as item, sum(b.actual_qty) as actual_qty,
                       sum(b.stock_value) as stock_value, sum(b.projected_qty) as projected_qty
                from bin b join item i2 on i2.name = b.item_code
                group by coalesce(i2.variant_of, i2.name)
                union all
                select i3.name, sum(b.actual_qty), sum(b.stock_value), sum(b.projected_qty)
                from bin b join item i3 on i3.name = b.item_code where i3.variant_of is not null
                group by i3.name
            ),
            below as (
                select r.parent as item from item_reorder r
                left join bin b on b.item_code = r.parent and b.warehouse = r.warehouse
                where coalesce(b.projected_qty, 0) < r.warehouse_reorder_level
                union
                select i4.name from item i4
                where i4.safety_stock > 0 and not exists (select 1 from item_reorder r where r.parent = i4.name)
                  and coalesce((select sum(projected_qty) from bin where item_code = i4.name), 0) < i4.safety_stock
            ),
            expiry as (
                select bt.item, min(bt.expiry_date) as next_expiry
                from batch bt
                where bt.expiry_date is not null and not bt.disabled
                  and (select coalesce(sum(actual_qty), 0) from stock_ledger_entry
                       where batch_no = bt.name and not is_cancelled) > 0
                group by bt.item
            )
            select i.item_code, i.item_name, i.item_group, i.stock_uom, i.brand, i.disabled, i.is_stock_item,
                   coalesce(s.actual_qty, 0)::float8 as actual_qty, coalesce(s.stock_value, 0)::float8 as stock_value,
                   i.standard_rate::float8 as standard_rate, i.image,
                   coalesce(s.projected_qty, 0)::float8 as projected_qty,
                   i.has_batch_no, i.has_serial_no, i.has_variants, i.variant_of,
                   (i.name in (select item from below)
                    or (i.has_variants and exists (select 1 from item v where v.variant_of = i.name
                                                   and v.name in (select item from below)))) as below_reorder,
                   (select min(e.next_expiry) from expiry e
                    where e.item = i.name or e.item in (select v.name from item v where v.variant_of = i.name))
                       as next_expiry,
                   (select count(*)::int from item v where v.variant_of = i.name) as variant_count
            from item i
            left join stock s on s.item = i.name
            """;

    public List<ItemRow> search(String text, String itemGroup, boolean includeDisabled, int limit) {
        return search(text, itemGroup, includeDisabled, Filter.ALL, true, null, limit);
    }

    /**
     * Elenco con ricerca (codice, nome, codice a barre, codice del modello), gruppo (con i
     * sottogruppi), filtro e, se {@code withVariants} è falso, i soli articoli "di testa"
     * (le varianti si vedono dentro il modello).
     */
    public List<ItemRow> search(String text, String itemGroup, boolean includeDisabled, Filter filter,
                                boolean withVariants, LocalDate expiringBy, int limit) {
        String like = text == null || text.isBlank() ? null : "%" + text.strip().toLowerCase() + "%";
        Filter f = filter == null ? Filter.ALL : filter;
        return jdbc.sql("select * from (" + ROW_SQL + """
                        where (cast(:like as text) is null
                               or lower(i.item_code) like :like or lower(i.item_name) like :like
                               or exists (select 1 from item_barcode ib where ib.parent = i.name and ib.barcode like :like)
                               or (not :variants and exists (select 1 from item v where v.variant_of = i.name
                                   and (lower(v.item_code) like :like or exists (select 1 from item_barcode vb
                                        where vb.parent = v.name and vb.barcode like :like)))))
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (:all or not i.disabled)
                          and (:variants or i.variant_of is null)
                        ) rows
                        where (:filter = 'ALL'
                               or (:filter = 'BELOW_REORDER' and below_reorder)
                               or (:filter = 'EXPIRING' and next_expiry is not null and next_expiry <= :by)
                               or (:filter = 'TEMPLATES' and has_variants))
                        order by lower(item_name)
                        limit :limit""")
                .param("like", like).param("grp", itemGroup == null || itemGroup.isBlank() ? null : itemGroup)
                .param("all", includeDisabled).param("variants", withVariants).param("filter", f.name())
                .param("by", expiringBy != null ? expiringBy : LocalDate.now())
                .param("limit", limit)
                .query(ItemRow.class).list();
    }

    /** Le varianti di un modello, con le loro giacenze. */
    public List<ItemRow> variants(String template) {
        return jdbc.sql("select * from (" + ROW_SQL + " where i.variant_of = :t) rows order by item_code")
                .param("t", template).query(ItemRow.class).list();
    }

    public Optional<Item> find(String itemCode) {
        return jdbc.sql("select " + COLUMNS + " from item where name = :code")
                .param("code", itemCode)
                .query((rs, n) -> map(rs, itemCode))
                .optional();
    }

    private Item map(ResultSet rs, String itemCode) throws SQLException {
        return new Item(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getString(6), rs.getString(7), rs.getBoolean(8), rs.getBoolean(9),
                rs.getString(10), rs.getDouble(11), rs.getDouble(12), rs.getBoolean(13), rs.getString(14),
                barcodes(itemCode), uoms(itemCode), null,
                rs.getBoolean(15), rs.getBoolean(16), rs.getString(17), rs.getBoolean(18), (Integer) rs.getObject(19),
                rs.getBoolean(20), rs.getString(21), rs.getBoolean(22), rs.getString(23), attributes(itemCode),
                rs.getDouble(24), rs.getInt(25), rs.getDouble(26), reorder(itemCode), rs.getBoolean(27));
    }

    public List<Item.Barcode> barcodes(String itemCode) {
        return jdbc.sql("select barcode, barcode_type, uom from item_barcode where parent = :code order by idx")
                .param("code", itemCode).query(Item.Barcode.class).list();
    }

    public List<Item.UomConversion> uoms(String itemCode) {
        return jdbc.sql("select uom, conversion_factor::float8 from uom_conversion_detail where parent = :code order by idx")
                .param("code", itemCode).query(Item.UomConversion.class).list();
    }

    public List<Item.VariantAttribute> attributes(String itemCode) {
        return jdbc.sql("select attribute, attribute_value from item_variant_attribute where parent = :code order by idx")
                .param("code", itemCode).query(Item.VariantAttribute.class).list();
    }

    public List<Item.Reorder> reorder(String itemCode) {
        return jdbc.sql("""
                        select warehouse, warehouse_reorder_level::float8, warehouse_reorder_qty::float8,
                               material_request_type
                        from item_reorder where parent = :code order by idx""")
                .param("code", itemCode).query(Item.Reorder.class).list();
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
                            allow_negative_stock, default_warehouse, has_batch_no, create_new_batch, batch_number_series,
                            has_expiry_date, shelf_life_in_days, has_serial_no, serial_no_series, has_variants,
                            variant_of, safety_stock, lead_time_days, min_order_qty, is_planning_item)
                        values (:code, :code, :name, :grp, :uom, :brand, :description, :image, :stock, :disabled,
                            :method, :valuation, :standard, :negative, :warehouse, :batch, :newBatch, :batchSeries,
                            :expiry, :shelfLife, :serial, :serialSeries, :variants, :variantOf, :safety, :leadTime,
                            :minOrder, :planning)""")
                .params(params(item))
                .update();
        saveChildren(item);
    }

    public void update(Item item) {
        jdbc.sql("""
                        update item set item_name = :name, item_group = :grp, stock_uom = :uom, brand = :brand,
                            description = :description, image = :image, is_stock_item = :stock, disabled = :disabled,
                            valuation_method = :method, valuation_rate = :valuation, standard_rate = :standard,
                            allow_negative_stock = :negative, default_warehouse = :warehouse,
                            has_batch_no = :batch, create_new_batch = :newBatch, batch_number_series = :batchSeries,
                            has_expiry_date = :expiry, shelf_life_in_days = :shelfLife, has_serial_no = :serial,
                            serial_no_series = :serialSeries, has_variants = :variants, variant_of = :variantOf,
                            safety_stock = :safety, lead_time_days = :leadTime, min_order_qty = :minOrder,
                            is_planning_item = :planning, modified = now()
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
        jdbc.sql("delete from item_variant_attribute where parent = :code").param("code", item.itemCode()).update();
        idx = 1;
        for (Item.VariantAttribute a : item.attributesOrEmpty()) {
            jdbc.sql("insert into item_variant_attribute (parent, idx, attribute, attribute_value) values (:p, :i, :a, :v)")
                    .param("p", item.itemCode()).param("i", idx++).param("a", a.attribute())
                    .param("v", a.attributeValue()).update();
        }
        jdbc.sql("delete from item_reorder where parent = :code").param("code", item.itemCode()).update();
        idx = 1;
        for (Item.Reorder r : item.reorderOrEmpty()) {
            jdbc.sql("""
                            insert into item_reorder (parent, idx, warehouse, warehouse_reorder_level,
                                warehouse_reorder_qty, material_request_type)
                            values (:p, :i, :w, :l, :q, :t)""")
                    .param("p", item.itemCode()).param("i", idx++).param("w", r.warehouse())
                    .param("l", r.warehouseReorderLevel()).param("q", r.warehouseReorderQty())
                    .param("t", r.materialRequestType()).update();
        }
    }

    private static Map<String, Object> params(Item item) {
        var map = new HashMap<String, Object>();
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
        map.put("planning", item.planning());
        map.put("batch", item.batched());
        map.put("newBatch", Boolean.TRUE.equals(item.createNewBatch()));
        map.put("batchSeries", item.batchNumberSeries());
        map.put("expiry", Boolean.TRUE.equals(item.hasExpiryDate()));
        map.put("shelfLife", item.shelfLifeInDays());
        map.put("serial", item.serialized());
        map.put("serialSeries", item.serialNoSeries());
        map.put("variants", item.template());
        map.put("variantOf", item.variantOf());
        map.put("safety", item.safetyStock() == null ? 0.0 : item.safetyStock());
        map.put("leadTime", item.leadTimeDays() == null ? 0 : item.leadTimeDays());
        map.put("minOrder", item.minOrderQty() == null ? 0.0 : item.minOrderQty());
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
                            or exists (select 1 from stock_ledger_entry where item_code = :c)
                            or exists (select 1 from bom where item = :c)
                            or exists (select 1 from bom_item where item_code = :c)
                            or exists (select 1 from work_order where production_item = :c)""")
                .param("c", itemCode).query(Boolean.class).single();
    }

    public boolean hasVariants(String itemCode) {
        return jdbc.sql("select exists (select 1 from item where variant_of = :c)")
                .param("c", itemCode).query(Boolean.class).single();
    }

    /** Variante con gli stessi valori degli attributi (item_variant.py: get_variant). */
    public Optional<String> variantWith(String template, List<Item.VariantAttribute> values, String exceptItem) {
        List<String> candidates = jdbc.sql("select name from item where variant_of = :t and name <> :x")
                .param("t", template).param("x", exceptItem == null ? "" : exceptItem).query(String.class).list();
        for (String candidate : candidates) {
            var mine = attributes(candidate);
            if (mine.size() == values.size() && mine.containsAll(values)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * {@code update_variants}: i campi comuni del modello passano alle varianti. Lotti e seriali
     * solo alle varianti senza movimenti; nome, prezzo, codici a barre e attributi restano loro.
     */
    public void copyTemplateToVariants(Item template) {
        jdbc.sql("""
                        update item v set item_group = t.item_group, brand = t.brand, description = t.description,
                            image = coalesce(v.image, t.image), is_stock_item = t.is_stock_item,
                            default_warehouse = t.default_warehouse, safety_stock = t.safety_stock,
                            lead_time_days = t.lead_time_days, min_order_qty = t.min_order_qty, modified = now()
                        from item t where t.name = :t and v.variant_of = t.name""")
                .param("t", template.itemCode()).update();
        jdbc.sql("""
                        update item v set has_batch_no = t.has_batch_no, create_new_batch = t.create_new_batch,
                            batch_number_series = t.batch_number_series, has_expiry_date = t.has_expiry_date,
                            shelf_life_in_days = t.shelf_life_in_days, has_serial_no = t.has_serial_no,
                            serial_no_series = t.serial_no_series, stock_uom = t.stock_uom,
                            valuation_method = t.valuation_method
                        from item t where t.name = :t and v.variant_of = t.name
                          and not exists (select 1 from stock_ledger_entry sle where sle.item_code = v.name)""")
                .param("t", template.itemCode()).update();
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

    /** Giacenze dell'articolo per magazzino, con impegnato, ordinato e previsto. */
    public record StockRow(String warehouse, double actualQty, double valuationRate, double stockValue,
                           double reservedQty, double orderedQty, double plannedQty, double reservedQtyForProduction,
                           double projectedQty, Double reorderLevel, Double reorderQty) {
    }

    public List<StockRow> stock(String itemCode) {
        return jdbc.sql("""
                        select coalesce(b.warehouse, r.warehouse) as warehouse, coalesce(b.actual_qty, 0)::float8 as actual_qty,
                               coalesce(b.valuation_rate, 0)::float8 as valuation_rate,
                               coalesce(b.stock_value, 0)::float8 as stock_value,
                               coalesce(b.reserved_qty, 0)::float8 as reserved_qty,
                               coalesce(b.ordered_qty, 0)::float8 as ordered_qty,
                               coalesce(b.planned_qty, 0)::float8 as planned_qty,
                               coalesce(b.reserved_qty_for_production, 0)::float8 as reserved_qty_for_production,
                               coalesce(b.projected_qty, 0)::float8 as projected_qty,
                               r.warehouse_reorder_level::float8 as reorder_level,
                               r.warehouse_reorder_qty::float8 as reorder_qty
                        from (select * from bin where item_code = :c) b
                        full join (select * from item_reorder where parent = :c) r on r.warehouse = b.warehouse
                        where r.warehouse is not null or b.actual_qty <> 0 or b.stock_value <> 0
                           or b.reserved_qty <> 0 or b.ordered_qty <> 0 or b.planned_qty <> 0
                           or b.reserved_qty_for_production <> 0
                        order by 1""")
                .param("c", itemCode).query(StockRow.class).list();
    }
}
