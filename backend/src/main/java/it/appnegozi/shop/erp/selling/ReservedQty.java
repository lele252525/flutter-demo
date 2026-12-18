/*
 * Tradotto da ERPNext (erpnext/stock/stock_balance.py: get_reserved_qty, update_bin_qty;
 * erpnext/stock/doctype/bin/bin.py: set_projected_qty).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 */
package it.appnegozi.shop.erp.selling;

import java.util.Collection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * "Impegnato" del Bin: quanto resta da consegnare degli ordini clienti confermati da
 * consegnare (non chiusi né annullati), nell'unità di magazzino. Poi la quantità prevista.
 */
@Component
public class ReservedQty {

    public record Key(String itemCode, String warehouse) {
    }

    private final JdbcClient jdbc;

    public ReservedQty(JdbcClient jdbc) {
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
                            update bin set reserved_qty = (
                                select coalesce(sum(greatest(r.qty - r.delivered_qty, 0) * r.conversion_factor), 0)
                                from sales_order_item r join sales_order o on o.name = r.parent
                                where o.status in ('To Deliver and Bill', 'To Deliver')
                                  and r.item_code = :item and r.warehouse = :wh),
                                projected_qty = actual_qty + ordered_qty + indented_qty + planned_qty
                                                - (select coalesce(sum(greatest(r.qty - r.delivered_qty, 0) * r.conversion_factor), 0)
                                                   from sales_order_item r join sales_order o on o.name = r.parent
                                                   where o.status in ('To Deliver and Bill', 'To Deliver')
                                                     and r.item_code = :item and r.warehouse = :wh)
                                                - reserved_qty_for_production
                            where item_code = :item and warehouse = :wh""")
                    .param("item", k.itemCode()).param("wh", k.warehouse()).update();
        }
    }
}
