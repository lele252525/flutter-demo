/*
 * Tradotto da ERPNext (erpnext/stock/doctype/batch/batch.py: Batch.autoname, validate,
 * get_batch_qty, get_batches_by_oldest / get_auto_batch_nos (FEFO), set_batch_nos,
 * make_batch; erpnext/stock/report/batch_wise_balance_history).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java/SQL; la valorizzazione resta per articolo e magazzino
 * (come "Do Not Use Batch-wise Valuation"); un lotto non va mai sotto zero.
 */
package it.appnegozi.shop.erp.stock.batch;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static it.appnegozi.shop.erp.core.Flt.QTY_PRECISION;
import static it.appnegozi.shop.erp.core.Flt.flt;

/**
 * Lotti: merce arrivata insieme, con la stessa data di produzione e di scadenza
 * (lenti a contatto, cosmetici, alimenti). Analogia Java: è un {@code @Service}
 * con il suo SQL dentro, come uno {@code JdbcTemplate}-DAO piccolo.
 */
@Service
public class BatchService {

    /** Modello di numerazione se l'articolo non ne ha uno suo. */
    public static final String DEFAULT_SERIES = "LOT-.YYYY.-";

    public record Batch(String name, String item, String itemName, LocalDate manufacturingDate, LocalDate expiryDate,
                        String description, boolean disabled, String referenceDoctype, String referenceName) {
    }

    /** Giacenza di un lotto in un magazzino. {@code daysToExpiry} negativo = scaduto. */
    public record BatchStock(String batchNo, String itemCode, String itemName, String warehouse, double qty,
                             String stockUom, LocalDate manufacturingDate, LocalDate expiryDate, Integer daysToExpiry,
                             boolean disabled) {
        public boolean expired() {
            return daysToExpiry != null && daysToExpiry < 0;
        }
    }

    /** Un movimento del lotto nel registro. */
    public record Movement(LocalDate postingDate, java.time.LocalTime postingTime, String warehouse, double actualQty,
                           String voucherType, String voucherNo) {
    }

    /** Un lotto in un magazzino: quello che si controlla dopo ogni registrazione. */
    public record BatchWarehouse(String batchNo, String warehouse) {
    }

    private final JdbcClient jdbc;
    private final NamingSeries naming;
    private final Clock clock;

    public BatchService(JdbcClient jdbc, NamingSeries naming, Clock clock) {
        this.jdbc = jdbc;
        this.naming = naming;
        this.clock = clock;
    }

    public Optional<Batch> find(String name) {
        return jdbc.sql("""
                        select b.name, b.item, i.item_name, b.manufacturing_date, b.expiry_date, b.description,
                               b.disabled, b.reference_doctype, b.reference_name
                        from batch b join item i on i.name = b.item where b.name = :n""")
                .param("n", name).query(Batch.class).optional();
    }

    public Batch get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Lotto", name));
    }

    /**
     * {@code Batch.autoname} + {@code validate}: crea il lotto. Senza codice lo numera con la serie
     * dell'articolo; con la scadenza obbligatoria e assente la calcola dalla durata
     * ({@code shelf_life_in_days}) a partire dalla data di produzione o da oggi.
     */
    public Batch create(String itemCode, String name, LocalDate manufacturingDate, LocalDate expiryDate,
                        String referenceDoctype, String referenceName) {
        var item = jdbc.sql("""
                        select has_batch_no, has_expiry_date, shelf_life_in_days, batch_number_series, item_name
                        from item where name = :i""")
                .param("i", itemCode)
                .query((rs, n) -> new Object[]{rs.getBoolean(1), rs.getBoolean(2), (Integer) rs.getObject(3),
                        rs.getString(4), rs.getString(5)})
                .optional().orElseThrow(() -> new ValidationError("L'articolo " + itemCode + " non esiste"));
        if (!(boolean) item[0]) {
            throw new ValidationError("L'articolo " + itemCode + " non è gestito a lotti");
        }
        LocalDate today = LocalDate.now(clock);
        String code = name == null || name.isBlank()
                ? naming.next(item[3] == null || ((String) item[3]).isBlank() ? DEFAULT_SERIES : (String) item[3], today)
                : name.strip();
        if (code.length() > 140) {
            throw new ValidationError("Il codice del lotto è troppo lungo (massimo 140 caratteri)");
        }
        if (find(code).isPresent()) {
            throw new ValidationError("Il lotto " + code + " esiste già");
        }
        LocalDate expiry = expiryDate;
        if ((boolean) item[1] && expiry == null) {
            Integer shelfLife = (Integer) item[2];
            if (shelfLife == null) {
                throw new ValidationError("Indica la scadenza del lotto " + code + " di " + item[4]);
            }
            expiry = (manufacturingDate != null ? manufacturingDate : today).plusDays(shelfLife);
        }
        validateDates(manufacturingDate, expiry);
        jdbc.sql("""
                        insert into batch (name, item, manufacturing_date, expiry_date, reference_doctype, reference_name)
                        values (:n, :i, :m, :e, :rt, :rn)""")
                .param("n", code).param("i", itemCode).param("m", manufacturingDate).param("e", expiry)
                .param("rt", referenceDoctype).param("rn", referenceName)
                .update();
        return get(code);
    }

    /** Si cambiano date, descrizione e disattivazione; codice e articolo restano. */
    public Batch update(String name, LocalDate manufacturingDate, LocalDate expiryDate, String description,
                        boolean disabled) {
        Batch current = get(name);
        boolean needsExpiry = jdbc.sql("select has_expiry_date from item where name = :i").param("i", current.item())
                .query(Boolean.class).single();
        if (needsExpiry && expiryDate == null) {
            throw new ValidationError("La scadenza del lotto " + name + " è obbligatoria");
        }
        validateDates(manufacturingDate, expiryDate);
        jdbc.sql("update batch set manufacturing_date = :m, expiry_date = :e, description = :d, disabled = :x where name = :n")
                .param("m", manufacturingDate).param("e", expiryDate)
                .param("d", description == null || description.isBlank() ? null : description.strip())
                .param("x", disabled).param("n", name)
                .update();
        return get(name);
    }

    private static void validateDates(LocalDate manufacturing, LocalDate expiry) {
        if (manufacturing != null && expiry != null && expiry.isBefore(manufacturing)) {
            throw new ValidationError("La scadenza non può essere prima della data di produzione");
        }
    }

    /** {@code get_batch_qty}: quanto c'è del lotto nel magazzino al momento indicato (null = adesso). */
    public double qty(String batchNo, String warehouse, LocalDateTime at) {
        return jdbc.sql("""
                        select coalesce(sum(actual_qty), 0)::float8 from stock_ledger_entry
                        where batch_no = :b and warehouse = :w and not is_cancelled
                          and (cast(:at as timestamp) is null or posting_datetime <= :at)""")
                .param("b", batchNo).param("w", warehouse).param("at", at)
                .query(Double.class).single();
    }

    /**
     * {@code get_auto_batch_nos} con FEFO: i lotti con merce nel magazzino a quel momento,
     * prima quelli che scadono prima (senza scadenza in fondo), poi i più vecchi.
     */
    public List<BatchStock> availableFefo(String itemCode, String warehouse, LocalDateTime at) {
        return jdbc.sql("""
                        select b.name as batch_no, b.item as item_code, i.item_name, cast(:w as text) as warehouse,
                               sum(sle.actual_qty)::float8 as qty, i.stock_uom, b.manufacturing_date, b.expiry_date,
                               (b.expiry_date - :today)::int as days_to_expiry, b.disabled
                        from batch b
                        join item i on i.name = b.item
                        join stock_ledger_entry sle on sle.batch_no = b.name and sle.warehouse = :w
                             and not sle.is_cancelled and sle.posting_datetime <= :at
                        where b.item = :i and not b.disabled
                        group by b.name, i.item_name, i.stock_uom
                        having sum(sle.actual_qty) > 0
                        order by b.expiry_date nulls last, b.creation, b.name""")
                .param("w", warehouse).param("i", itemCode).param("at", at).param("today", LocalDate.now(clock))
                .query(BatchStock.class).list();
    }

    /**
     * Lotti con giacenza (report "Batch-Wise Balance History" e scadenze). {@code expiringWithinDays}
     * tiene solo quelli che scadono entro quei giorni (scaduti compresi).
     */
    public List<BatchStock> stock(String itemCode, String warehouse, Integer expiringWithinDays, boolean includeEmpty) {
        LocalDate today = LocalDate.now(clock);
        return jdbc.sql("""
                        select b.name as batch_no, b.item as item_code, i.item_name, s.warehouse,
                               coalesce(s.qty, 0)::float8 as qty, i.stock_uom, b.manufacturing_date, b.expiry_date,
                               (b.expiry_date - :today)::int as days_to_expiry, b.disabled
                        from batch b
                        join item i on i.name = b.item
                        left join (select batch_no, warehouse, sum(actual_qty) as qty from stock_ledger_entry
                                   where batch_no is not null and not is_cancelled group by batch_no, warehouse) s
                               on s.batch_no = b.name
                        where (cast(:item as text) is null or b.item = :item)
                          and (cast(:wh as text) is null or s.warehouse in (
                               select c.name from warehouse c, warehouse p
                               where p.name = :wh and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (:empty or coalesce(s.qty, 0) <> 0)
                          and (cast(:days as int) is null or (b.expiry_date is not null and b.expiry_date <= :limit))
                        order by b.expiry_date nulls last, i.item_name, b.name, s.warehouse""")
                .param("today", today).param("item", blank(itemCode) ? null : itemCode)
                .param("wh", blank(warehouse) ? null : warehouse).param("empty", includeEmpty)
                .param("days", expiringWithinDays)
                .param("limit", today.plusDays(expiringWithinDays == null ? 0 : expiringWithinDays))
                .query(BatchStock.class).list();
    }

    /** I lotti di un articolo (anche vuoti), per le tendine. */
    /** I movimenti del lotto, i più recenti per primi. */
    public List<Movement> movements(String batchNo) {
        return jdbc.sql("""
                        select posting_date, posting_time, warehouse, actual_qty::float8, voucher_type, voucher_no
                        from stock_ledger_entry where batch_no = :b and not is_cancelled
                        order by posting_datetime desc, creation desc""")
                .param("b", batchNo).query(Movement.class).list();
    }

    public List<Batch> ofItem(String itemCode) {
        return jdbc.sql("""
                        select b.name, b.item, i.item_name, b.manufacturing_date, b.expiry_date, b.description,
                               b.disabled, b.reference_doctype, b.reference_name
                        from batch b join item i on i.name = b.item
                        where b.item = :i order by b.expiry_date nulls last, b.creation desc""")
                .param("i", itemCode).query(Batch.class).list();
    }

    /**
     * Dopo ogni conferma o annullamento: nessun lotto può andare sotto zero, in nessun momento
     * (anche un movimento retrodatato o l'annullamento di un carico lo controllano).
     */
    public void validateBalances(Collection<BatchWarehouse> touched) {
        for (BatchWarehouse bw : touched.stream().distinct().toList()) {
            var worst = jdbc.sql("""
                            select running::float8, posting_date, voucher_no from (
                                select sum(actual_qty) over (order by posting_datetime, creation) as running,
                                       posting_date, voucher_no
                                from stock_ledger_entry
                                where batch_no = :b and warehouse = :w and not is_cancelled) t
                            where running < 0 order by running limit 1""")
                    .param("b", bw.batchNo()).param("w", bw.warehouse())
                    .query((rs, n) -> new Object[]{rs.getDouble(1), rs.getObject(2, LocalDate.class), rs.getString(3)})
                    .optional();
            if (worst.isPresent()) {
                Object[] w = worst.get();
                throw new ValidationError(String.format(
                        "Il lotto %s in %s non basta: mancano %s unità (%s del %s)", bw.batchNo(), bw.warehouse(),
                        formatQty(Math.abs((double) w[0])), w[2],
                        ((LocalDate) w[1]).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
            }
        }
    }

    /** Giorni alla scadenza (negativi se scaduto), null senza scadenza. */
    public Integer daysToExpiry(LocalDate expiry) {
        return expiry == null ? null : (int) ChronoUnit.DAYS.between(LocalDate.now(clock), expiry);
    }

    private static String formatQty(double qty) {
        double q = flt(qty, QTY_PRECISION);
        return q == Math.rint(q) ? String.valueOf((long) q) : String.valueOf(q);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
