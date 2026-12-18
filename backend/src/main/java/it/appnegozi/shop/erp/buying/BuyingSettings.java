/*
 * Ispirato a ERPNext (erpnext/buying/doctype/buying_settings; stock_settings:
 * over_delivery_receipt_allowance). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Impostazioni degli acquisti (nella riga unica delle impostazioni di magazzino). */
@Service
public class BuyingSettings {

    /**
     * {@code overReceiptAllowance}: quanto si può ricevere in più dell'ordinato, in percentuale;
     * {@code defaultVatRate}: l'aliquota IVA proposta sulle righe.
     */
    public record Values(double overReceiptAllowance, double defaultVatRate) {
    }

    private final JdbcClient jdbc;

    public BuyingSettings(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Values get() {
        return jdbc.sql("""
                        select over_receipt_allowance::float8 as over_receipt_allowance,
                               default_vat_rate::float8 as default_vat_rate
                        from stock_settings limit 1""")
                .query(Values.class).optional().orElse(new Values(0, 22));
    }

    @Transactional
    public Values save(Values v) {
        if (v.overReceiptAllowance() < 0 || v.overReceiptAllowance() > 100) {
            throw new ValidationError("La tolleranza sul ricevuto va da 0 a 100 %");
        }
        if (v.defaultVatRate() < 0 || v.defaultVatRate() >= 100) {
            throw new ValidationError("L'aliquota IVA va da 0 a 99 %");
        }
        jdbc.sql("update stock_settings set over_receipt_allowance = :a, default_vat_rate = :v")
                .param("a", v.overReceiptAllowance()).param("v", v.defaultVatRate()).update();
        return get();
    }
}
