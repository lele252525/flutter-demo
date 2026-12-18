package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.TaxIds;
import it.appnegozi.shop.erp.core.ValidationError;
import java.util.Locale;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** I dati dell'azienda (riga unica), modificabili solo dal titolare. */
@Service
public class CompanyService {

    private final JdbcClient jdbc;

    public CompanyService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Company get() {
        return jdbc.sql("""
                        select company_name, tax_id, fiscal_code, tax_regime, address_line, pincode, city, province,
                               country, phone, email, pec, iban, rea_office, rea_number
                        from company where id = 1""")
                .query(Company.class).optional()
                .orElse(new Company(null, null, null, "RF01", null, null, null, null, "IT", null, null, null, null,
                        null, null));
    }

    @Transactional
    public Company save(Company c) {
        String country = blank(c.country()) ? "IT" : c.country().strip().toUpperCase(Locale.ROOT);
        if (!country.matches("[A-Z]{2}")) {
            throw new ValidationError("Nazione: il codice ISO di 2 lettere");
        }
        String vat = TaxIds.normalizeVat(c.taxId(), country);
        if ("IT".equals(country) && vat != null && !TaxIds.validItalianVat(vat)) {
            throw new ValidationError("Partita IVA " + vat + " non valida");
        }
        String cf = TaxIds.normalizeFiscalCode(c.fiscalCode());
        if (cf != null && !TaxIds.validFiscalCode(cf)) {
            throw new ValidationError("Codice fiscale non valido");
        }
        String regime = blank(c.taxRegime()) ? "RF01" : c.taxRegime().strip().toUpperCase(Locale.ROOT);
        if (!Company.TAX_REGIMES.containsKey(regime)) {
            throw new ValidationError("Regime fiscale non valido: " + regime);
        }
        String province = upper(c.province());
        if (province != null && !province.matches("[A-Z]{2}")) {
            throw new ValidationError("Provincia: la sigla di 2 lettere");
        }
        String pincode = CustomerService.clean(c.pincode(), 10);
        if ("IT".equals(country) && pincode != null && !pincode.matches("\\d{5}")) {
            throw new ValidationError("CAP: 5 cifre");
        }
        String iban = TaxIds.normalizeIban(c.iban());
        if (iban != null && !TaxIds.validIban(iban)) {
            throw new ValidationError("IBAN non valido: controlla le cifre");
        }
        String rea = upper(c.reaOffice());
        if (rea != null && !rea.matches("[A-Z]{2}")) {
            throw new ValidationError("Ufficio REA: la sigla della provincia");
        }
        for (String mail : new String[]{c.email(), c.pec()}) {
            if (!blank(mail) && !mail.strip().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
                throw new ValidationError("Indirizzo email non valido: " + mail.strip());
            }
        }
        jdbc.sql("""
                        update company set company_name = :name, tax_id = :vat, fiscal_code = :cf, tax_regime = :regime,
                            address_line = :address, pincode = :pincode, city = :city, province = :province,
                            country = :country, phone = :phone, email = :email, pec = :pec, iban = :iban,
                            rea_office = :reaOffice, rea_number = :reaNumber, modified = now()
                        where id = 1""")
                .param("name", CustomerService.clean(c.companyName(), 200)).param("vat", vat).param("cf", cf)
                .param("regime", regime).param("address", CustomerService.clean(c.addressLine(), 200))
                .param("pincode", pincode).param("city", CustomerService.clean(c.city(), 100))
                .param("province", province).param("country", country)
                .param("phone", CustomerService.clean(c.phone(), 50)).param("email", CustomerService.clean(c.email(), 200))
                .param("pec", CustomerService.clean(c.pec(), 200)).param("iban", iban).param("reaOffice", rea)
                .param("reaNumber", CustomerService.clean(c.reaNumber(), 20)).update();
        return get();
    }

    /** Il prossimo progressivo d'invio SDI: 5 caratteri in base 36 (00001, ..., 0000A, ...). */
    @Transactional
    public String nextSdiProgressive() {
        int n = jdbc.sql("update company set sdi_progressive = sdi_progressive + 1 where id = 1 returning sdi_progressive")
                .query(Integer.class).single();
        String s = Integer.toString(n, 36).toUpperCase(Locale.ROOT);
        if (s.length() > 5) {
            throw new ValidationError("Progressivo d'invio SDI esaurito");
        }
        return "0".repeat(5 - s.length()) + s;
    }

    private static String upper(String s) {
        return blank(s) ? null : s.strip().toUpperCase(Locale.ROOT);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
