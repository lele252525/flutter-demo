/*
 * Tradotto da ERPNext (erpnext/stock/stock_balance.py: get_ordered_qty, update_bin_qty;
 * erpnext/stock/doctype/bin/bin.py: set_projected_qty).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 */
package it.appnegozi.shop.erp.buying;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * "Ordinato" del Bin: quanto manca ancora da ricevere degli ordini confermati (non chiusi né
 * annullati), nell'unità di magazzino. Poi la quantità prevista.
 */
@Component
public class OrderedQty {

    /** Coppia articolo / magazzino da ricalcolare. */
    public record Key(String itemCode, String warehouse) {
    }

    private final JdbcClient jdbc;

    public OrderedQty(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void refresh(Collection<Key> keys) {
        for (Key k : keys) {
            jdbc.sql("""
                            insert into bin (item_code, warehouse, stock_uom)
                            select :item, :wh, stock_uom from item where name = :item and is_stock_item
                            on conflict (item_code, warehouse) do nothing""")
                    .param("item", k.itemCode()).param("wh", k.warehouse()).update();
            jdbc.sql("""
                            update bin set ordered_qty = (
                                select coalesce(sum(greatest(r.qty - r.received_qty, 0) * r.conversion_factor), 0)
                                from purchase_order_item r join purchase_order o on o.name = r.parent
                                where o.status = 'To Receive' and r.item_code = :item and r.warehouse = :wh)
                            where item_code = :item and warehouse = :wh""")
                    .param("item", k.itemCode()).param("wh", k.warehouse()).update();
            jdbc.sql("""
                            update bin set projected_qty = actual_qty + ordered_qty + indented_qty + planned_qty
                                                           - reserved_qty - reserved_qty_for_production
                            where item_code = :item and warehouse = :wh""")
                    .param("item", k.itemCode()).param("wh", k.warehouse()).update();
        }
    }
}
