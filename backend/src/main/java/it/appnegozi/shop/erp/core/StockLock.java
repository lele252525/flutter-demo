/*
 * Equivalente del "for update" che ERPNext usa sul registro di magazzino
 * (erpnext/stock/stock_ledger.py: get_previous_sle_of_current_voucher, for_update=True).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: un unico lock di PostgreSQL.
 */
package it.appnegozi.shop.erp.core;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Due conferme contemporanee sullo stesso magazzino calcolerebbero i saldi
 * partendo dagli stessi numeri. Il lock ("advisory lock" di PostgreSQL) le
 * mette in fila: dura fino alla fine della transazione. Ogni negozio ha il
 * suo database, quindi negozi diversi non si aspettano tra loro.
 */
@Component
public class StockLock {

    private static final long STOCK_KEY = 0x5704_C0DEL;

    private final JdbcClient jdbc;

    public StockLock(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void acquire() {
        jdbc.sql("select pg_advisory_xact_lock(:key)").param("key", STOCK_KEY).query().singleRow();
    }
}
