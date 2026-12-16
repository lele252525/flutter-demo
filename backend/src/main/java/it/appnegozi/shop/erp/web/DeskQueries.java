package it.appnegozi.shop.erp.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Cifre della scrivania. */
@Component
public class DeskQueries {

    public record Numbers(long activeItems, double stockValue, long outOfStock, long drafts) {
    }

    private final JdbcClient jdbc;

    public DeskQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Numbers numbers() {
        return jdbc.sql("""
                        select (select count(*) from item where not disabled) as active_items,
                               (select coalesce(sum(stock_value), 0)::float8 from bin) as stock_value,
                               (select count(*) from item i where not i.disabled and i.is_stock_item and not i.has_variants
                                  and coalesce((select sum(actual_qty) from bin b where b.item_code = i.name), 0) <= 0)
                                  as out_of_stock,
                               (select count(*) from stock_entry where docstatus = 0)
                                 + (select count(*) from stock_reconciliation where docstatus = 0) as drafts""")
                .query(Numbers.class).single();
    }
}
