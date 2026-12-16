/*
 * Tradotto da ERPNext v14 (erpnext/stock/doctype/serial_no/serial_no.py: get_serial_nos,
 * validate_serial_no, process_serial_no, update_serial_nos_after_submit, get_auto_serial_nos,
 * get_item_details / get_serial_no_details; Serial No: set_status, set_purchase_details,
 * set_sales_details, validate_warehouse). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java/SQL. Lo stato di ogni numero di serie si ricalcola
 * ripercorrendo il registro (entra, esce, entra...): così anche movimenti retrodatati
 * e annullamenti restano coerenti.
 */
package it.appnegozi.shop.erp.stock.serial;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Numeri di serie: ogni pezzo ha il suo (orologi, occhiali firmati, elettronica). */
@Service
public class SerialNoService {

    public static final String DEFAULT_SERIES = "SN-.#####";
    /** Tipi di documento di consegna al cliente: uscire con uno di questi = venduto. */
    public static final Set<String> DELIVERY_VOUCHERS = Set.of("Delivery Note", "Sales Invoice", "POS Invoice");

    public record SerialNo(String name, String itemCode, String itemName, String warehouse, String batchNo,
                           String status, String purchaseDocumentType, String purchaseDocumentNo, LocalDate purchaseDate,
                           String deliveryDocumentType, String deliveryDocumentNo, LocalDate deliveryDate,
                           LocalDate warrantyExpiryDate, String description) {
    }

    /** Un passaggio del pezzo nel registro. */
    public record Movement(LocalDate postingDate, LocalTime postingTime, String warehouse, boolean inward,
                           String voucherType, String voucherNo, String batchNo) {
    }

    private final JdbcClient jdbc;
    private final NamingSeries naming;
    private final Clock clock;

    public SerialNoService(JdbcClient jdbc, NamingSeries naming, Clock clock) {
        this.jdbc = jdbc;
        this.naming = naming;
        this.clock = clock;
    }

    /** {@code get_serial_nos}: uno per riga (anche separati da virgole o spazi), senza doppioni. */
    public static List<String> parse(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String part : text.strip().split("[\\s,;]+")) {
            if (part.isBlank()) continue;
            if (part.length() > 140) {
                throw new ValidationError("Il numero di serie " + part.substring(0, 20) + "… è troppo lungo");
            }
            if (!result.add(part)) {
                throw new ValidationError("Il numero di serie " + part + " compare più volte");
            }
        }
        return List.copyOf(result);
    }

    public static String join(Collection<String> serials) {
        return serials == null || serials.isEmpty() ? null : String.join("\n", serials);
    }

    public Optional<SerialNo> find(String name) {
        return jdbc.sql("""
                        select s.name, s.item_code, i.item_name, s.warehouse, s.batch_no, s.status,
                               s.purchase_document_type, s.purchase_document_no, s.purchase_date,
                               s.delivery_document_type, s.delivery_document_no, s.delivery_date,
                               s.warranty_expiry_date, s.description
                        from serial_no s join item i on i.name = s.item_code where s.name = :n""")
                .param("n", name).query(SerialNo.class).optional();
    }

    public SerialNo get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Numero di serie", name));
    }

    public List<SerialNo> list(String itemCode, String warehouse, String status, String text, int limit) {
        return jdbc.sql("""
                        select s.name, s.item_code, i.item_name, s.warehouse, s.batch_no, s.status,
                               s.purchase_document_type, s.purchase_document_no, s.purchase_date,
                               s.delivery_document_type, s.delivery_document_no, s.delivery_date,
                               s.warranty_expiry_date, s.description
                        from serial_no s join item i on i.name = s.item_code
                        where (cast(:item as text) is null or s.item_code = :item)
                          and (cast(:wh as text) is null or s.warehouse = :wh)
                          and (cast(:status as text) is null or s.status = :status)
                          and (cast(:like as text) is null or lower(s.name) like :like)
                        order by s.item_code, s.name limit :limit""")
                .param("item", blank(itemCode) ? null : itemCode).param("wh", blank(warehouse) ? null : warehouse)
                .param("status", blank(status) ? null : status)
                .param("like", blank(text) ? null : "%" + text.strip().toLowerCase() + "%")
                .param("limit", Math.min(Math.max(limit, 1), 2000))
                .query(SerialNo.class).list();
    }

    /** I numeri di serie di un articolo che si trovano adesso nel magazzino. */
    public List<String> inWarehouse(String itemCode, String warehouse) {
        return jdbc.sql("select name from serial_no where item_code = :i and warehouse = :w order by name")
                .param("i", itemCode).param("w", warehouse).query(String.class).list();
    }

    /** I numeri di serie che erano nel magazzino al momento indicato (per gli inventari retrodatati). */
    public List<String> inWarehouseAt(String itemCode, String warehouse, java.time.LocalDateTime at) {
        return jdbc.sql("""
                        select serial from (
                            select distinct on (s.serial) s.serial, s.actual_qty, s.warehouse
                            from (select unnest(serial_nos) as serial, actual_qty, warehouse, posting_datetime, creation
                                  from stock_ledger_entry
                                  where item_code = :i and serial_nos is not null and not is_cancelled
                                    and posting_datetime <= :at) s
                            order by s.serial, s.posting_datetime desc, s.creation desc) last
                        where actual_qty > 0 and warehouse = :w order by serial""")
                .param("i", itemCode).param("w", warehouse).param("at", at)
                .query(String.class).list();
    }

    /** {@code get_auto_serial_nos}: numeri nuovi dalla serie dell'articolo. */
    public List<String> generate(String itemCode, int count) {
        String series = jdbc.sql("select serial_no_series from item where name = :i").param("i", itemCode)
                .query(String.class).optional().orElse(null);
        if (series == null || series.isBlank()) {
            throw new ValidationError("Indica i numeri di serie di " + itemCode
                    + " (oppure imposta la numerazione automatica nell'articolo)");
        }
        List<String> result = new ArrayList<>();
        LocalDate today = LocalDate.now(clock);
        while (result.size() < count) {
            String candidate = naming.next(series, today);
            if (find(candidate).isEmpty()) {
                result.add(candidate);
            }
        }
        return result;
    }

    /**
     * {@code validate_serial_no} prima della registrazione: i numeri esistenti devono essere
     * dell'articolo giusto. Dove si trovano lo controlla {@link #refresh} sul registro.
     */
    public void validateBelongTo(String itemCode, Collection<String> serials) {
        if (serials.isEmpty()) return;
        List<Object[]> wrong = jdbc.sql("""
                        select s.name, i.item_name from serial_no s join item i on i.name = s.item_code
                        where s.name in (:names) and s.item_code <> :item""")
                .param("names", serials).param("item", itemCode)
                .query((rs, n) -> new Object[]{rs.getString(1), rs.getString(2)}).list();
        if (!wrong.isEmpty()) {
            throw new ValidationError("Il numero di serie " + wrong.getFirst()[0] + " è di un altro articolo ("
                    + wrong.getFirst()[1] + ")");
        }
    }

    /**
     * {@code update_serial_nos_after_submit} + {@code set_status}: dopo una conferma o un
     * annullamento ripercorre il registro di ogni numero di serie toccato. Un pezzo entra in un
     * magazzino ed esce da quello stesso magazzino, a turno: altrimenti errore e si torna indietro.
     */
    public void refresh(Collection<String> serials) {
        for (String serial : new LinkedHashSet<>(serials)) {
            List<Object[]> history = jdbc.sql("""
                            select item_code, warehouse, actual_qty > 0, voucher_type, voucher_no, posting_date, batch_no
                            from stock_ledger_entry
                            where serial_nos @> array[cast(:s as text)] and not is_cancelled
                            order by posting_datetime, creation""")
                    .param("s", serial)
                    .query((rs, n) -> new Object[]{rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getString(4),
                            rs.getString(5), rs.getObject(6, LocalDate.class), rs.getString(7)})
                    .list();
            String location = null;
            String item = null;
            String batch = null;
            Object[] firstIn = null;
            Object[] lastOut = null;
            for (Object[] h : history) {
                item = (String) h[0];
                String warehouse = (String) h[1];
                boolean inward = (boolean) h[2];
                String when = ((LocalDate) h[5]).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                if (inward) {
                    if (location != null) {
                        throw new ValidationError("Il numero di serie " + serial + " è già in " + location
                                + ": non può entrare di nuovo con " + h[4] + " del " + when);
                    }
                    location = warehouse;
                    if (firstIn == null) firstIn = h;
                    batch = (String) h[6];
                } else {
                    if (!warehouse.equals(location)) {
                        throw new ValidationError("Il numero di serie " + serial + " non è in " + warehouse
                                + " il " + when + " (" + h[4] + ")"
                                + (location == null ? "" : ": si trova in " + location));
                    }
                    location = null;
                    lastOut = h;
                }
            }
            if (history.isEmpty()) {
                // mai registrato (o tutti i documenti annullati): resta in anagrafica, fuori dal negozio
                jdbc.sql("update serial_no set warehouse = null, status = 'Inactive', modified = now() where name = :s")
                        .param("s", serial).update();
                continue;
            }
            String status = location != null ? "Active"
                    : lastOut != null && DELIVERY_VOUCHERS.contains((String) lastOut[3]) ? "Delivered" : "Inactive";
            jdbc.sql("""
                            insert into serial_no (name, item_code, warehouse, batch_no, status,
                                purchase_document_type, purchase_document_no, purchase_date,
                                delivery_document_type, delivery_document_no, delivery_date)
                            values (:s, :item, :wh, :batch, :status, :pt, :pn, :pd, :dt, :dn, :dd)
                            on conflict (name) do update set warehouse = excluded.warehouse,
                                batch_no = excluded.batch_no, status = excluded.status,
                                purchase_document_type = excluded.purchase_document_type,
                                purchase_document_no = excluded.purchase_document_no,
                                purchase_date = excluded.purchase_date,
                                delivery_document_type = excluded.delivery_document_type,
                                delivery_document_no = excluded.delivery_document_no,
                                delivery_date = excluded.delivery_date, modified = now()""")
                    .param("s", serial).param("item", item).param("wh", location).param("batch", batch)
                    .param("status", status)
                    .param("pt", firstIn == null ? null : firstIn[3]).param("pn", firstIn == null ? null : firstIn[4])
                    .param("pd", firstIn == null ? null : firstIn[5])
                    .param("dt", location == null && lastOut != null ? lastOut[3] : null)
                    .param("dn", location == null && lastOut != null ? lastOut[4] : null)
                    .param("dd", location == null && lastOut != null ? lastOut[5] : null)
                    .update();
        }
    }

    /** La storia di un pezzo: dove è entrato e da dove è uscito. */
    public List<Movement> history(String serial) {
        return jdbc.sql("""
                        select posting_date, posting_time, warehouse, actual_qty > 0 as inward, voucher_type, voucher_no,
                               batch_no
                        from stock_ledger_entry
                        where serial_nos @> array[cast(:s as text)] and not is_cancelled
                        order by posting_datetime, creation""")
                .param("s", serial).query(Movement.class).list();
    }

    /** Si cambiano solo garanzia e note: il resto lo decide il registro. */
    public SerialNo update(String name, LocalDate warrantyExpiryDate, String description) {
        get(name);
        jdbc.sql("update serial_no set warranty_expiry_date = :w, description = :d, modified = now() where name = :n")
                .param("w", warrantyExpiryDate).param("d", blank(description) ? null : description.strip())
                .param("n", name).update();
        return get(name);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
