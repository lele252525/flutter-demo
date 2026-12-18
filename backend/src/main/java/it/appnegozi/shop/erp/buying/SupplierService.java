/*
 * Ispirato a ERPNext (erpnext/buying/doctype/supplier/supplier.py).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: controlli dell'anagrafica dell'MVP "SGA" (partita IVA con cifra di controllo,
 * almeno partita IVA o codice fiscale, provincia, IBAN); eliminazione solo se mai usato.
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Anagrafica dei fornitori. */
@Service
public class SupplierService {

    public static final String NAMING_SERIES = "FOR-.#####";
    private static final String COLUMNS = """
            name, supplier_name, is_individual as individual, country, tax_id, fiscal_code, address_line, pincode,
            city, province, email, phone, pec, iban, contact_person, payment_days, payment_end_of_month,
            lead_time_days, notes, disabled""";

    private final JdbcClient jdbc;
    private final NamingSeries naming;
    private final Clock clock;

    public SupplierService(JdbcClient jdbc, NamingSeries naming, Clock clock) {
        this.jdbc = jdbc;
        this.naming = naming;
        this.clock = clock;
    }

    public Optional<Supplier> find(String name) {
        return jdbc.sql("select " + COLUMNS + " from supplier where name = :n").param("n", name)
                .query(Supplier.class).optional();
    }

    public Supplier get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Fornitore", name));
    }

    /** Un fornitore che si può usare in un documento nuovo. */
    public Supplier requireActive(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationError("Scegli il fornitore");
        }
        Supplier s = find(name.strip()).orElseThrow(() -> new ValidationError("Il fornitore " + name + " non esiste"));
        if (s.disabled()) {
            throw new ValidationError("Il fornitore " + s.supplierName() + " è disattivato");
        }
        return s;
    }

    /** Elenco con ordini da ricevere e debito residuo. {@code q}: nome, codice, partita IVA, città. */
    public List<Supplier.Summary> list(String q, boolean includeDisabled) {
        String like = q == null || q.isBlank() ? null : "%" + q.strip().toLowerCase(Locale.ROOT) + "%";
        return jdbc.sql("""
                        select s.name, s.supplier_name, s.tax_id, s.city, s.phone, s.email, s.disabled,
                               (select count(*) from purchase_order o where o.supplier = s.name and o.status = 'To Receive')::int
                                   as open_orders,
                               coalesce((select sum(i.outstanding_amount) from purchase_invoice i
                                         where i.supplier = s.name and i.status = 'Submitted'), 0)::float8 as outstanding,
                               coalesce((select sum(i.outstanding_amount) from purchase_invoice i
                                         where i.supplier = s.name and i.status = 'Submitted' and i.due_date < :today), 0)::float8
                                   as overdue
                        from supplier s
                        where (:all or not s.disabled)
                          and (cast(:like as text) is null or lower(s.name) like :like or lower(s.supplier_name) like :like
                               or coalesce(s.tax_id, '') like :like or lower(coalesce(s.city, '')) like :like
                               or lower(coalesce(s.fiscal_code, '')) like :like)
                        order by lower(s.supplier_name), s.name""")
                .param("all", includeDisabled).param("like", like).param("today", LocalDate.now(clock))
                .query(Supplier.Summary.class).list();
    }

    @Transactional
    public Supplier create(Supplier.Form form) {
        String name = blank(form.name()) ? naming.next(NAMING_SERIES, LocalDate.now(clock)) : form.name().strip();
        if (!name.matches("[\\p{L}\\p{N}._\\- ]{1,140}")) {
            throw new ValidationError("Il codice del fornitore può avere lettere, cifre, spazi, punto, trattino e trattino basso");
        }
        if (find(name).isPresent()) {
            throw new ValidationError("Esiste già un fornitore con il codice " + name);
        }
        Supplier s = validate(name, form);
        jdbc.sql("""
                        insert into supplier (name, supplier_name, is_individual, country, tax_id, fiscal_code, address_line,
                            pincode, city, province, email, phone, pec, iban, contact_person, payment_days,
                            payment_end_of_month, lead_time_days, notes, disabled)
                        values (:name, :supplierName, :individual, :country, :taxId, :fiscalCode, :addressLine, :pincode,
                            :city, :province, :email, :phone, :pec, :iban, :contactPerson, :paymentDays,
                            :paymentEndOfMonth, :leadTimeDays, :notes, :disabled)""")
                .paramSource(s).update();
        return get(name);
    }

    @Transactional
    public Supplier update(String name, Supplier.Form form) {
        get(name);
        Supplier s = validate(name, form);
        jdbc.sql("""
                        update supplier set supplier_name = :supplierName, is_individual = :individual, country = :country,
                            tax_id = :taxId, fiscal_code = :fiscalCode, address_line = :addressLine, pincode = :pincode,
                            city = :city, province = :province, email = :email, phone = :phone, pec = :pec, iban = :iban,
                            contact_person = :contactPerson, payment_days = :paymentDays,
                            payment_end_of_month = :paymentEndOfMonth, lead_time_days = :leadTimeDays, notes = :notes,
                            disabled = :disabled, modified = now()
                        where name = :name""")
                .paramSource(s).update();
        return get(name);
    }

    /** Si elimina solo un fornitore mai usato nei documenti; i suoi articoli e prezzi se ne vanno con lui. */
    @Transactional
    public void delete(String name) {
        Supplier s = get(name);
        Integer used = jdbc.sql("""
                        select (select count(*) from purchase_order where supplier = :n)
                             + (select count(*) from purchase_receipt where supplier = :n)
                             + (select count(*) from purchase_invoice where supplier = :n)""")
                .param("n", name).query(Integer.class).single();
        if (used > 0) {
            throw new ValidationError(s.supplierName() + " compare in ordini, ricevimenti o fatture: non si può eliminare. "
                    + "Se non serve più, disattivalo.");
        }
        jdbc.sql("delete from item_supplier where supplier = :n").param("n", name).update();
        jdbc.sql("delete from supplier where name = :n").param("n", name).update();
    }

    /** Scadenza di una fattura secondo i termini del fornitore ("30 gg DF FM"). */
    public LocalDate dueDate(Supplier s, LocalDate billDate) {
        LocalDate due = billDate.plusDays(s.paymentDays());
        return s.paymentEndOfMonth() ? due.withDayOfMonth(due.lengthOfMonth()) : due;
    }

    private Supplier validate(String name, Supplier.Form f) {
        String supplierName = clean(f.supplierName(), 200);
        if (supplierName == null) {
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
        if (vat != null && vat.length() > 30) {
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
            jdbc.sql("select name from supplier where country = :c and tax_id = :v and name <> :n")
                    .param("c", country).param("v", v).param("n", name).query(String.class).optional()
                    .ifPresent(other -> {
                        throw new ValidationError("La partita IVA " + v + " è già del fornitore " + other);
                    });
        }
        String province = blank(f.province()) ? null : f.province().strip().toUpperCase(Locale.ROOT);
        if (province != null && !province.matches("[A-Z]{2}")) {
            throw new ValidationError("Provincia: la sigla di 2 lettere");
        }
        String iban = TaxIds.normalizeIban(f.iban());
        if (iban != null && !TaxIds.validIban(iban)) {
            throw new ValidationError("IBAN non valido: controlla le cifre");
        }
        String email = clean(f.email(), 200);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new ValidationError("Indirizzo email non valido");
        }
        String pec = clean(f.pec(), 200);
        if (pec != null && !pec.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new ValidationError("Indirizzo PEC non valido");
        }
        int days = f.paymentDays() == null ? 0 : f.paymentDays();
        if (days < 0 || days > 365) {
            throw new ValidationError("I giorni di pagamento vanno da 0 a 365");
        }
        int lead = f.leadTimeDays() == null ? 0 : f.leadTimeDays();
        if (lead < 0 || lead > 365) {
            throw new ValidationError("I giorni di consegna vanno da 0 a 365");
        }
        return new Supplier(name, supplierName, Boolean.TRUE.equals(f.individual()), country, vat, cf,
                clean(f.addressLine(), 200), clean(f.pincode(), 10), clean(f.city(), 100), province, email,
                clean(f.phone(), 50), pec, iban, clean(f.contactPerson(), 140), days,
                Boolean.TRUE.equals(f.paymentEndOfMonth()), lead, clean(f.notes(), 4000),
                Boolean.TRUE.equals(f.disabled()));
    }

    private static String clean(String s, int max) {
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
