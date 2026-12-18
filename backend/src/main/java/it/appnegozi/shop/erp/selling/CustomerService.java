/*
 * Ispirato a ERPNext (erpnext/selling/doctype/customer/customer.py: validate, check_credit_limit;
 * erpnext/accounts/party.py: get_due_date). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: controlli dell'anagrafica dell'MVP "SGA" (partita IVA con cifra di controllo,
 * codice fiscale, codice destinatario SDI di 7 caratteri, nome e cognome dei privati).
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.TaxIds;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Anagrafica dei clienti. */
@Service
public class CustomerService {

    public static final String NAMING_SERIES = "CLI-.#####";
    private static final String COLUMNS = """
            name, customer_name, is_individual as individual, first_name, last_name, country, tax_id, fiscal_code,
            address_line, pincode, city, province, email, phone, pec, sdi_code, contact_person, payment_days,
            payment_end_of_month, payment_mode, discount_pct::float8 as discount_pct, price_list,
            credit_limit::float8 as credit_limit, notes, disabled""";

    private final JdbcClient jdbc;
    private final NamingSeries naming;
    private final Clock clock;

    public CustomerService(JdbcClient jdbc, NamingSeries naming, Clock clock) {
        this.jdbc = jdbc;
        this.naming = naming;
        this.clock = clock;
    }

    public Optional<Customer> find(String name) {
        return jdbc.sql("select " + COLUMNS + " from customer where name = :n").param("n", name)
                .query(Customer.class).optional();
    }

    public Customer get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Cliente", name));
    }

    /** Un cliente che si può usare in un documento nuovo. */
    public Customer requireActive(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationError("Scegli il cliente");
        }
        Customer c = find(name.strip()).orElseThrow(() -> new ValidationError("Il cliente " + name + " non esiste"));
        if (c.disabled()) {
            throw new ValidationError("Il cliente " + c.customerName() + " è disattivato");
        }
        return c;
    }

    /** Elenco. {@code q}: nome, codice, partita IVA, codice fiscale, città. */
    public List<Customer.Summary> list(String q, boolean includeDisabled) {
        String like = q == null || q.isBlank() ? null : "%" + q.strip().toLowerCase(Locale.ROOT) + "%";
        return jdbc.sql("""
                        select c.name, c.customer_name, c.tax_id, c.city, c.phone, c.email, c.disabled,
                               (select count(*) from sales_order o where o.customer = c.name
                                  and o.status in ('To Deliver and Bill', 'To Deliver'))::int as open_orders,
                               (select count(*) from delivery_note d where d.customer = c.name
                                  and d.status = 'To Bill')::int as to_bill,
                               coalesce((select sum(i.outstanding_amount) from sales_invoice i
                                         where i.customer = c.name and i.status = 'Submitted'), 0)::float8
                                   as outstanding,
                               coalesce((select sum(i.outstanding_amount) from sales_invoice i
                                         where i.customer = c.name and i.status = 'Submitted'
                                           and i.document_type <> 'TD04' and i.outstanding_amount > 0 and i.due_date < :today), 0)::float8 as overdue
                        from customer c
                        where (:all or not c.disabled)
                          and (cast(:like as text) is null or lower(c.name) like :like or lower(c.customer_name) like :like
                               or coalesce(c.tax_id, '') like :like or lower(coalesce(c.city, '')) like :like
                               or lower(coalesce(c.fiscal_code, '')) like :like)
                        order by lower(c.customer_name), c.name""")
                .param("all", includeDisabled).param("like", like).param("today", LocalDate.now(clock))
                .query(Customer.Summary.class).list();
    }

    @Transactional
    public Customer create(Customer.Form form) {
        String name = blank(form.name()) ? naming.next(NAMING_SERIES, LocalDate.now(clock)) : form.name().strip();
        if (!name.matches("[\\p{L}\\p{N}._\\- ]{1,140}")) {
            throw new ValidationError("Il codice del cliente può avere lettere, cifre, spazi, punto, trattino e trattino basso");
        }
        if (find(name).isPresent()) {
            throw new ValidationError("Esiste già un cliente con il codice " + name);
        }
        Customer c = validate(name, form);
        jdbc.sql("""
                        insert into customer (name, customer_name, is_individual, first_name, last_name, country, tax_id,
                            fiscal_code, address_line, pincode, city, province, email, phone, pec, sdi_code, contact_person,
                            payment_days, payment_end_of_month, payment_mode, discount_pct, price_list, credit_limit,
                            notes, disabled)
                        values (:name, :customerName, :individual, :firstName, :lastName, :country, :taxId, :fiscalCode,
                            :addressLine, :pincode, :city, :province, :email, :phone, :pec, :sdiCode, :contactPerson,
                            :paymentDays, :paymentEndOfMonth, :paymentMode, :discountPct, :priceList, :creditLimit,
                            :notes, :disabled)""")
                .paramSource(c).update();
        return get(name);
    }

    @Transactional
    public Customer update(String name, Customer.Form form) {
        get(name);
        Customer c = validate(name, form);
        jdbc.sql("""
                        update customer set customer_name = :customerName, is_individual = :individual,
                            first_name = :firstName, last_name = :lastName, country = :country, tax_id = :taxId,
                            fiscal_code = :fiscalCode, address_line = :addressLine, pincode = :pincode, city = :city,
                            province = :province, email = :email, phone = :phone, pec = :pec, sdi_code = :sdiCode,
                            contact_person = :contactPerson, payment_days = :paymentDays,
                            payment_end_of_month = :paymentEndOfMonth, payment_mode = :paymentMode,
                            discount_pct = :discountPct, price_list = :priceList, credit_limit = :creditLimit,
                            notes = :notes, disabled = :disabled, modified = now()
                        where name = :name""")
                .paramSource(c).update();
        return get(name);
    }

    /** Si elimina solo un cliente mai usato nei documenti. */
    @Transactional
    public void delete(String name) {
        Customer c = get(name);
        Integer used = jdbc.sql("""
                        select (select count(*) from quotation where customer = :n)
                             + (select count(*) from sales_order where customer = :n)
                             + (select count(*) from delivery_note where customer = :n)
                             + (select count(*) from sales_invoice where customer = :n)""")
                .param("n", name).query(Integer.class).single();
        if (used > 0) {
            throw new ValidationError(c.customerName() + " compare in offerte, ordini, DDT o fatture: non si può eliminare. "
                    + "Se non serve più, disattivalo.");
        }
        jdbc.sql("delete from customer where name = :n").param("n", name).update();
    }

    /** Scadenza di una fattura secondo i termini del cliente ("30 gg DF FM"). */
    public LocalDate dueDate(Customer c, LocalDate invoiceDate) {
        LocalDate due = invoiceDate.plusDays(c.paymentDays());
        return c.paymentEndOfMonth() ? due.withDayOfMonth(due.lengthOfMonth()) : due;
    }

    /**
     * {@code check_credit_limit}: crediti aperti più ordini confermati non ancora fatturati più
     * il nuovo importo non superano il fido del cliente.
     */
    public void checkCreditLimit(Customer c, double additional, String exceptOrder) {
        if (c.creditLimit() == null || c.creditLimit() <= 0) {
            return;
        }
        double exposure = jdbc.sql("""
                        select coalesce((select sum(outstanding_amount)
                                         from sales_invoice where customer = :c and status = 'Submitted'), 0)
                             + coalesce((select sum(greatest(r.qty - r.billed_qty, 0) * r.rate * (1 - r.discount_pct / 100)
                                                    * (1 + r.vat_rate / 100))
                                         from sales_order_item r join sales_order o on o.name = r.parent
                                         where o.customer = :c and o.name <> :except
                                           and o.status in ('To Deliver and Bill', 'To Deliver', 'To Bill')), 0)""")
                .param("c", c.name()).param("except", exceptOrder == null ? "" : exceptOrder)
                .query(Double.class).single();
        if (exposure + additional > c.creditLimit() + 0.005) {
            throw new ValidationError(String.format(Locale.ITALY,
                    "%s supera il fido di %,.2f €: tra fatture da incassare e ordini aperti arriverebbe a %,.2f €",
                    c.customerName(), c.creditLimit(), exposure + additional));
        }
    }

    private Customer validate(String name, Customer.Form f) {
        boolean individual = Boolean.TRUE.equals(f.individual());
        String first = clean(f.firstName(), 60);
        String last = clean(f.lastName(), 60);
        String customerName = clean(f.customerName(), 200);
        if (individual) {
            if (first == null || last == null) {
                throw new ValidationError("Per un privato indica nome e cognome (servono nella fattura elettronica)");
            }
            if (customerName == null) customerName = first + " " + last;
        } else {
            first = null;
            last = null;
        }
        if (customerName == null) {
            throw new ValidationError("Indica la ragione sociale oppure nome e cognome");
        }
        String country = blank(f.country()) ? "IT" : f.country().strip().toUpperCase(Locale.ROOT);
        if (!country.matches("[A-Z]{2}")) {
            throw new ValidationError("Nazione: il codice ISO di 2 lettere (IT, DE, FR...)");
        }
        String vat = TaxIds.normalizeVat(f.taxId(), country);
        if ("IT".equals(country) && vat != null && !TaxIds.validItalianVat(vat)) {
            throw new ValidationError("Partita IVA " + vat + " non valida");
        }
        if (vat != null && vat.length() > 28) {
            throw new ValidationError("Partita IVA troppo lunga");
        }
        String cf = TaxIds.normalizeFiscalCode(f.fiscalCode());
        if (cf != null && !TaxIds.validFiscalCode(cf)) {
            throw new ValidationError("Codice fiscale non valido: 16 lettere e cifre, oppure 11 cifre");
        }
        if ("IT".equals(country) && vat == null && cf == null) {
            throw new ValidationError("Indica almeno partita IVA o codice fiscale (servono per le fatture elettroniche)");
        }
        if (vat != null) {
            String v = vat;
            jdbc.sql("select name from customer where country = :c and tax_id = :v and name <> :n")
                    .param("c", country).param("v", v).param("n", name).query(String.class).optional()
                    .ifPresent(other -> {
                        throw new ValidationError("La partita IVA " + v + " è già del cliente " + other);
                    });
        }
        String province = blank(f.province()) ? null : f.province().strip().toUpperCase(Locale.ROOT);
        if (province != null && !province.matches("[A-Z]{2}")) {
            throw new ValidationError("Provincia: la sigla di 2 lettere");
        }
        String pincode = clean(f.pincode(), 10);
        if ("IT".equals(country) && pincode != null && !pincode.matches("\\d{5}")) {
            throw new ValidationError("CAP: 5 cifre");
        }
        String email = clean(f.email(), 200);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new ValidationError("Indirizzo email non valido");
        }
        String pec = clean(f.pec(), 200);
        if (pec != null && !pec.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new ValidationError("Indirizzo PEC non valido");
        }
        String sdi = blank(f.sdiCode()) ? "0000000" : f.sdiCode().strip().toUpperCase(Locale.ROOT);
        if (sdi.length() == 6) {
            throw new ValidationError("Il codice di 6 caratteri è un ufficio della Pubblica Amministrazione: "
                    + "le fatture verso la PA (formato FPA12) non sono ancora gestite");
        }
        if (!sdi.matches("[A-Z0-9]{7}")) {
            throw new ValidationError("Codice destinatario SDI: 7 lettere o cifre (0000000 se il cliente non ne ha uno)");
        }
        int days = f.paymentDays() == null ? 0 : f.paymentDays();
        if (days < 0 || days > 365) {
            throw new ValidationError("I giorni di pagamento vanno da 0 a 365");
        }
        String mode = blank(f.paymentMode()) ? null : f.paymentMode().strip().toUpperCase(Locale.ROOT);
        if (mode != null && !Customer.PAYMENT_MODES.containsKey(mode)) {
            throw new ValidationError("Modalità di pagamento non valida: " + mode);
        }
        double discount = f.discountPct() == null ? 0 : f.discountPct();
        if (discount < 0 || discount >= 100) {
            throw new ValidationError("Lo sconto del cliente va da 0 a 99 %");
        }
        String priceList = blank(f.priceList()) ? null : f.priceList().strip();
        if (priceList != null) {
            Boolean selling = jdbc.sql("select selling from price_list where name = :n").param("n", priceList)
                    .query(Boolean.class).optional()
                    .orElseThrow(() -> new ValidationError("Il listino " + priceList + " non esiste"));
            if (!selling) {
                throw new ValidationError("Il listino " + priceList + " non è un listino di vendita");
            }
        }
        if (f.creditLimit() != null && f.creditLimit() < 0) {
            throw new ValidationError("Il fido non può essere negativo");
        }
        Double credit = f.creditLimit() == null || f.creditLimit() == 0 ? null : f.creditLimit();
        return new Customer(name, customerName, individual, first, last, country, vat, cf, clean(f.addressLine(), 200),
                pincode, clean(f.city(), 100), province, email, clean(f.phone(), 50), pec, sdi,
                clean(f.contactPerson(), 140), days, Boolean.TRUE.equals(f.paymentEndOfMonth()), mode, discount,
                priceList, credit, clean(f.notes(), 4000), Boolean.TRUE.equals(f.disabled()));
    }

    static String clean(String s, int max) {
        if (blank(s)) {
            return null;
        }
        String v = s.strip();
        if (v.length() > max) {
            throw new ValidationError("Testo troppo lungo (al massimo " + max + " caratteri): " + v.substring(0, 20) + "…");
        }
        return v;
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
