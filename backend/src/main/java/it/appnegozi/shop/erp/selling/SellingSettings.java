/*
 * Ispirato a ERPNext (erpnext/selling/doctype/selling_settings; stock_settings:
 * over_delivery_receipt_allowance). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Impostazioni delle vendite (nella riga unica delle impostazioni di magazzino). */
@Service
public class SellingSettings {

    /**
     * {@code sellingPriceList}: il listino proposto a chi non ne ha uno suo;
     * {@code defaultPaymentMode}: la modalità di pagamento MPxx proposta in fattura;
     * {@code overDeliveryAllowance}: quanto si può consegnare in più dell'ordinato, in percentuale;
     * {@code defaultVatRate}: l'aliquota IVA proposta (la stessa degli acquisti).
     */
    public record Values(String sellingPriceList, String defaultPaymentMode, double overDeliveryAllowance,
                         double defaultVatRate) {
    }

    private final JdbcClient jdbc;

    public SellingSettings(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Values get() {
        return jdbc.sql("""
                        select selling_price_list, default_payment_mode,
                               over_delivery_allowance::float8 as over_delivery_allowance,
                               default_vat_rate::float8 as default_vat_rate
                        from stock_settings limit 1""")
                .query(Values.class).optional().orElse(new Values(null, "MP05", 0, 22));
    }

    @Transactional
    public Values save(Values v) {
        String list = v.sellingPriceList() == null || v.sellingPriceList().isBlank() ? null : v.sellingPriceList().strip();
        if (list != null && !jdbc.sql("select exists (select 1 from price_list where name = :n and selling)")
                .param("n", list).query(Boolean.class).single()) {
            throw new ValidationError("Il listino " + list + " non è un listino di vendita");
        }
        String mode = v.defaultPaymentMode() == null ? "MP05" : v.defaultPaymentMode().strip();
        if (!Customer.PAYMENT_MODES.containsKey(mode)) {
            throw new ValidationError("Modalità di pagamento non valida: " + mode);
        }
        if (v.overDeliveryAllowance() < 0 || v.overDeliveryAllowance() > 100) {
            throw new ValidationError("La tolleranza sul consegnato va da 0 a 100 %");
        }
        jdbc.sql("update stock_settings set selling_price_list = :l, default_payment_mode = :m, over_delivery_allowance = :a")
                .param("l", list).param("m", mode).param("a", v.overDeliveryAllowance()).update();
        return get();
    }
}
