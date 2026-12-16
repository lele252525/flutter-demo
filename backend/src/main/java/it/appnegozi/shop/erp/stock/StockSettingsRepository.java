package it.appnegozi.shop.erp.stock;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Legge e salva l'unica riga di {@code stock_settings}. */
@Repository
public class StockSettingsRepository {

    private final JdbcClient jdbc;

    public StockSettingsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public StockSettings get() {
        return jdbc.sql("""
                        select item_group, stock_uom, default_warehouse, valuation_method, allow_negative_stock,
                               auto_batch_fefo, expiry_warning_days
                        from stock_settings""")
                .query((rs, n) -> new StockSettings(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getBoolean(5), rs.getBoolean(6), rs.getInt(7)))
                .single();
    }

    public void save(StockSettings s) {
        jdbc.sql("""
                        update stock_settings set item_group = :itemGroup, stock_uom = :stockUom,
                               default_warehouse = :warehouse, valuation_method = :method,
                               allow_negative_stock = :negative, auto_batch_fefo = :fefo,
                               expiry_warning_days = :days""")
                .param("itemGroup", s.itemGroup())
                .param("stockUom", s.stockUom())
                .param("warehouse", s.defaultWarehouse())
                .param("method", s.valuationMethod())
                .param("negative", s.allowNegativeStock())
                .param("fefo", s.fefo())
                .param("days", s.expiryWarningDaysOrDefault())
                .update();
    }

    /** Ci sono già movimenti di articoli senza metodo proprio? (stock_settings.py: il metodo non si cambia più) */
    public boolean hasLedgerForDefaultMethod() {
        return jdbc.sql("""
                        select exists (select 1 from stock_ledger_entry sle join item i on i.name = sle.item_code
                                       where i.valuation_method is null and not sle.is_cancelled)""")
                .query(Boolean.class).single();
    }
}
