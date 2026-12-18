/*
 * Ispirato a ERPNext (erpnext/stock/doctype/delivery_note/delivery_note.py: validate, on_submit,
 * on_cancel, update_status_updater_args, make_sales_return; erpnext/selling/doctype/sales_order/
 * sales_order.py: make_delivery_note; erpnext/controllers/sales_and_purchase_return.py).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: regole del DDT dell'MVP "SGA": numero assegnato all'emissione, in ordine e senza
 * buchi; scarico del magazzino all'emissione; riapertura che storna il movimento e conserva il
 * numero; causali non fatturabili (conto visione, riparazione, omaggio...).
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.buying.Money;
import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Documenti di trasporto: preparazione, emissione (scarico), resi, riapertura e annullamento. */
@Service
public class DeliveryNoteService {

    public static final String NAMING_SERIES = "DDT-.YYYY.-";
    private static final String DRAFT_SERIES = DeliveryNote.DRAFT_PREFIX + ".#####";

    private final JdbcClient jdbc;
    private final CustomerService customers;
    private final SalesOrderService orders;
    private final SalesLines lines;
    private final SalesStock stock;
    private final SellingSettings settings;
    private final WarehouseService warehouses;
    private final StockSettingsRepository stockSettings;
    private final NamingSeries naming;
    private final Clock clock;

    public DeliveryNoteService(JdbcClient jdbc, CustomerService customers, SalesOrderService orders, SalesLines lines,
                               SalesStock stock, SellingSettings settings, WarehouseService warehouses,
                               StockSettingsRepository stockSettings, NamingSeries naming, Clock clock) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.orders = orders;
        this.lines = lines;
        this.stock = stock;
        this.settings = settings;
        this.warehouses = warehouses;
        this.stockSettings = stockSettings;
        this.naming = naming;
        this.clock = clock;
    }

    // =====================================================================
    // lettura
    // =====================================================================

    private record Header(String name, String customer, String customerName, LocalDate postingDate,
                          String setWarehouse, String transportReason, String shipName, String shipAddress,
                          String shipPincode, String shipCity, String shipProvince, String shipCountry,
                          String transportBy, String carrier, String freightTerms, String goodsAppearance,
                          Integer packages, Double grossWeight, Double netWeight, OffsetDateTime transportStart,
                          boolean isReturn, String returnAgainst, String status, double totalQty, double netTotal,
                          double totalTaxes, double grandTotal, double totalCost, double perBilled,
                          String stockEntry, String remarks, String owner) {
    }

    public Optional<DeliveryNote> find(String name) {
        return jdbc.sql("""
                        select d.name, d.customer, c.customer_name, d.posting_date, d.set_warehouse, d.transport_reason,
                               d.ship_name, d.ship_address, d.ship_pincode, d.ship_city, d.ship_province, d.ship_country,
                               d.transport_by, d.carrier, d.freight_terms, d.goods_appearance, d.packages,
                               d.gross_weight::float8 as gross_weight, d.net_weight::float8 as net_weight,
                               d.transport_start, d.is_return, d.return_against, d.status,
                               d.total_qty::float8 as total_qty, d.net_total::float8 as net_total,
                               d.total_taxes::float8 as total_taxes, d.grand_total::float8 as grand_total,
                               d.total_cost::float8 as total_cost, d.per_billed::float8 as per_billed,
                               d.stock_entry, d.remarks, d.owner
                        from delivery_note d join customer c on c.name = d.customer where d.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new DeliveryNote(h.name(), h.customer(), h.customerName(), h.postingDate(), h.setWarehouse(),
                        h.transportReason(), h.shipName(), h.shipAddress(), h.shipPincode(), h.shipCity(),
                        h.shipProvince(), h.shipCountry(), h.transportBy(), h.carrier(), h.freightTerms(),
                        h.goodsAppearance(), h.packages(), h.grossWeight(), h.netWeight(), h.transportStart(),
                        h.isReturn(), h.returnAgainst(), h.status(), h.totalQty(), h.netTotal(), h.totalTaxes(),
                        h.grandTotal(), h.totalCost(), h.perBilled(), h.stockEntry(), h.remarks(), h.owner(),
                        items(h.name())));
    }

    public DeliveryNote get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("DDT", name));
    }

    List<DeliveryNote.Item> items(String parent) {
        return jdbc.sql("""
                        select name, idx, item_code, item_name, qty::float8 as qty, uom, stock_uom,
                               conversion_factor::float8 as conversion_factor, stock_qty::float8 as stock_qty,
                               rate::float8 as rate, discount_pct::float8 as discount_pct, amount::float8 as amount,
                               vat_rate::float8 as vat_rate, vat_nature, warehouse, sales_order, so_detail, return_of,
                               returned_qty::float8 as returned_qty, billed_qty::float8 as billed_qty, batch_no,
                               batch_detail, serial_no, incoming_rate::float8 as incoming_rate, remarks
                        from delivery_note_item where parent = :p order by idx""")
                .param("p", parent).query(DeliveryNote.Item.class).list();
    }

    /** {@code status}: uno stato, oppure "returns" (resi dei clienti). {@code month}: 2026-12. */
    public List<DeliveryNote.Summary> list(String status, String customer, String month, int limit) {
        LocalDate from = null;
        LocalDate to = null;
        if (month != null && !month.isBlank()) {
            try {
                from = YearMonth.parse(month.strip()).atDay(1);
                to = from.plusMonths(1);
            } catch (DateTimeParseException e) {
                throw new ValidationError("Mese non valido: usa il formato 2026-12");
            }
        }
        return jdbc.sql("""
                        select d.name, d.customer, c.customer_name, d.posting_date, d.transport_reason, d.is_return,
                               d.status, d.grand_total::float8 as grand_total, d.per_billed::float8 as per_billed,
                               d.packages,
                               (select string_agg(distinct r.sales_order, ', ') from delivery_note_item r
                                where r.parent = d.name and r.sales_order is not null) as orders
                        from delivery_note d join customer c on c.name = d.customer
                        where (cast(:status as text) is null or d.status = :status
                               or (:status = 'returns' and d.is_return))
                          and (cast(:customer as text) is null or d.customer = :customer)
                          and (cast(:from as date) is null or (d.posting_date >= :from and d.posting_date < :to))
                        order by case when d.status = 'Draft' then 0 else 1 end, d.posting_date desc, d.name desc
                        limit :limit""")
                .param("status", QuotationService.blankToNull(status))
                .param("customer", QuotationService.blankToNull(customer)).param("from", from).param("to", to)
                .param("limit", Math.min(Math.max(limit, 1), 500))
                .query(DeliveryNote.Summary.class).list();
    }

    // =====================================================================
    // bozza
    // =====================================================================

    @Transactional
    public DeliveryNote create(DeliveryNote.Form form, String owner) {
        LocalDate date = form.postingDate() == null ? LocalDate.now(clock) : form.postingDate();
        String warehouse = headerWarehouse(form.setWarehouse());
        String name = naming.next(DRAFT_SERIES, date);
        jdbc.sql("""
                        insert into delivery_note (name, customer, posting_date, set_warehouse, owner)
                        values (:n, :c, :d, :w, :o)""")
                .param("n", name).param("c", customers.requireActive(form.customer()).name()).param("d", date)
                .param("w", warehouse).param("o", owner).update();
        save(name, form, date, false, null);
        return get(name);
    }

    @Transactional
    public DeliveryNote update(String name, DeliveryNote.Form form) {
        DeliveryNote d = get(name);
        requireDraft(d);
        LocalDate date = form.postingDate() == null ? d.postingDate() : form.postingDate();
        if (d.numbered() && date.getYear() != d.postingDate().getYear()) {
            throw new ValidationError("Il DDT ha già il numero " + name + ": la data deve restare nell'anno "
                    + d.postingDate().getYear());
        }
        save(name, form, date, d.isReturn(), d.returnAgainst());
        return get(name);
    }

    /**
     * {@code make_delivery_note}: un DDT in bozza con quello che resta da consegnare degli ordini
     * indicati (tutti dello stesso cliente).
     */
    @Transactional
    public DeliveryNote fromOrders(List<String> orderNames, String owner) {
        if (orderNames == null || orderNames.isEmpty()) {
            throw new ValidationError("Scegli almeno un ordine");
        }
        String customer = null;
        String warehouse = null;
        List<DeliveryNote.Row> rows = new ArrayList<>();
        for (String on : new LinkedHashSet<>(orderNames)) {
            SalesOrder o = orders.get(on);
            if (!o.toDeliver()) {
                throw new ValidationError("L'ordine " + on + " non ha niente da consegnare (" + statusLabel(o.status()) + ")");
            }
            if (customer != null && !customer.equals(o.customer())) {
                throw new ValidationError("Un DDT è per un solo cliente: gli ordini scelti sono di clienti diversi");
            }
            customer = o.customer();
            if (warehouse == null) warehouse = o.setWarehouse();
            for (SalesOrder.Item i : o.items()) {
                if (i.pendingQty() > 0) {
                    rows.add(new DeliveryNote.Row(null, null, i.pendingQty(), null, null, null, null, null, i.name(),
                            null, null, null, null));
                }
            }
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Gli ordini scelti sono già consegnati per intero");
        }
        return create(new DeliveryNote.Form(customer, LocalDate.now(clock), warehouse, "Vendita", null, null, null, null,
                null, null, "Mittente", null, null, null, null, null, null, null, null, rows), owner);
    }

    /** {@code make_sales_return}: reso in bozza di quello che si può ancora rendere del DDT. */
    @Transactional
    public DeliveryNote makeReturn(String name, String owner) {
        DeliveryNote original = get(name);
        if (original.isReturn()) {
            throw new ValidationError(name + " è già un reso");
        }
        if (!submitted(original)) {
            throw new ValidationError("Si rende solo la merce di un DDT emesso");
        }
        List<DeliveryNote.Row> rows = new ArrayList<>();
        for (DeliveryNote.Item i : original.items()) {
            if (i.returnableQty() > 0) {
                rows.add(new DeliveryNote.Row(null, null, i.returnableQty(), null, null, null, null, null, null, i.name(),
                        defaultReturnBatch(i), i.serialNo(), null));
            }
        }
        if (rows.isEmpty()) {
            throw new ValidationError("La merce del DDT " + name + " è già stata resa tutta");
        }
        LocalDate date = LocalDate.now(clock);
        String draft = naming.next(DRAFT_SERIES, date);
        jdbc.sql("""
                        insert into delivery_note (name, customer, posting_date, set_warehouse, is_return, return_against,
                            transport_reason, owner)
                        values (:n, :c, :d, :w, true, :r, 'Reso', :o)""")
                .param("n", draft).param("c", original.customer()).param("d", date).param("w", original.setWarehouse())
                .param("r", name).param("o", owner).update();
        save(draft, new DeliveryNote.Form(original.customer(), date, original.setWarehouse(), "Reso", null, null, null,
                null, null, null, "Destinatario", null, null, null, null, null, null, null,
                "Reso del DDT " + name, rows), date, true, name);
        return get(draft);
    }

    private static String defaultReturnBatch(DeliveryNote.Item i) {
        if (i.batchNo() != null) return i.batchNo();
        Map<String, Double> b = SalesStock.parseBatches(i.batchDetail());
        return b.size() == 1 ? b.keySet().iterator().next() : null;
    }

    private String headerWarehouse(String requested) {
        String warehouse = QuotationService.blankToNull(requested);
        if (warehouse == null) warehouse = stockSettings.get().defaultWarehouse();
        if (warehouse == null) {
            throw new ValidationError("Indica il magazzino da cui parte la merce");
        }
        warehouses.validateForTransaction(warehouse);
        return warehouse;
    }

    private void save(String name, DeliveryNote.Form f, LocalDate date, boolean isReturn, String returnAgainst) {
        Customer customer = customers.requireActive(f.customer());
        String warehouse = headerWarehouse(f.setWarehouse());
        String reason = isReturn ? "Reso" : (QuotationService.blankToNull(f.transportReason()) == null ? "Vendita"
                : f.transportReason().strip());
        if (!DeliveryNote.REASONS.contains(reason)) {
            throw new ValidationError("Causale del trasporto non valida: " + reason);
        }
        if (!isReturn && "Reso".equals(reason)) {
            throw new ValidationError("Il reso di un cliente si registra dal DDT originale (\"Reso del cliente\")");
        }
        String by = QuotationService.blankToNull(f.transportBy()) == null ? "Mittente" : f.transportBy().strip();
        if (!DeliveryNote.TRANSPORT_BY.contains(by)) {
            throw new ValidationError("Trasporto a cura di: mittente, destinatario o vettore");
        }
        String carrier = CustomerService.clean(f.carrier(), 200);
        if ("Vettore".equals(by) && carrier == null) {
            throw new ValidationError("Con il trasporto a cura del vettore indica il vettore");
        }
        String freight = QuotationService.blankToNull(f.freightTerms());
        if (freight != null && !freight.equals("Franco") && !freight.equals("Assegnato")) {
            throw new ValidationError("Porto: franco o assegnato");
        }
        if (f.packages() != null && f.packages() < 0) {
            throw new ValidationError("Il numero di colli non può essere negativo");
        }
        if ((f.grossWeight() != null && f.grossWeight() < 0) || (f.netWeight() != null && f.netWeight() < 0)) {
            throw new ValidationError("Il peso non può essere negativo");
        }
        if (f.grossWeight() != null && f.netWeight() != null && f.netWeight() > f.grossWeight() + 1e-9) {
            throw new ValidationError("Il peso netto non può superare il lordo");
        }
        String province = upper(f.shipProvince());
        if (province != null && !province.matches("[A-Z]{2}")) {
            throw new ValidationError("Provincia di destinazione: la sigla di 2 lettere");
        }
        String country = upper(f.shipCountry());
        if (country != null && !country.matches("[A-Z]{2}")) {
            throw new ValidationError("Nazione di destinazione: il codice di 2 lettere");
        }

        List<Map<String, Object>> rows = validateRows(f.items(), customer, warehouse, date, isReturn, returnAgainst);
        double net = Money.eur(rows.stream().mapToDouble(r -> (double) r.get("amount")).sum());
        double taxes = Vat.taxes(rows.stream()
                .map(r -> new Vat.Amount((double) r.get("vat"), (String) r.get("nature"), (double) r.get("amount")))
                .toList());
        double qty = Money.qty(rows.stream().mapToDouble(r -> (double) r.get("qty")).sum());

        jdbc.sql("""
                        update delivery_note set customer = :c, posting_date = :d, set_warehouse = :w, transport_reason = :reason,
                            ship_name = :shipName, ship_address = :shipAddress, ship_pincode = :shipPincode, ship_city = :shipCity,
                            ship_province = :shipProvince, ship_country = :shipCountry, transport_by = :by, carrier = :carrier,
                            freight_terms = :freight, goods_appearance = :appearance, packages = :packages,
                            gross_weight = :gross, net_weight = :netWeight, transport_start = :start, remarks = :remarks,
                            total_qty = :qty, net_total = :net, total_taxes = :tax, grand_total = :net + :tax, modified = now()
                        where name = :n""")
                .param("n", name).param("c", customer.name()).param("d", date).param("w", warehouse)
                .param("reason", reason).param("shipName", CustomerService.clean(f.shipName(), 200))
                .param("shipAddress", CustomerService.clean(f.shipAddress(), 200))
                .param("shipPincode", CustomerService.clean(f.shipPincode(), 10))
                .param("shipCity", CustomerService.clean(f.shipCity(), 100)).param("shipProvince", province)
                .param("shipCountry", country).param("by", by).param("carrier", carrier).param("freight", freight)
                .param("appearance", CustomerService.clean(f.goodsAppearance(), 100)).param("packages", f.packages())
                .param("gross", f.grossWeight()).param("netWeight", f.netWeight()).param("start", f.transportStart())
                .param("remarks", CustomerService.clean(f.remarks(), 4000)).param("qty", qty).param("net", net)
                .param("tax", taxes).update();
        jdbc.sql("delete from delivery_note_item where parent = :p").param("p", name).update();
        for (Map<String, Object> r : rows) {
            jdbc.sql("""
                            insert into delivery_note_item (parent, idx, item_code, item_name, qty, uom, stock_uom,
                                conversion_factor, stock_qty, rate, discount_pct, amount, vat_rate, vat_nature, warehouse,
                                sales_order, so_detail, return_of, batch_no, serial_no, remarks)
                            values (:p, :idx, :item, :itemName, :qty, :uom, :stockUom, :cf, :stockQty, :rate, :disc,
                                :amount, :vat, :nature, :wh, :so, :soDetail, :returnOf, :batch, :serial, :remarks)""")
                    .params(r).param("p", name).update();
        }
    }

    private List<Map<String, Object>> validateRows(List<DeliveryNote.Row> input, Customer customer, String warehouse,
                                                   LocalDate date, boolean isReturn, String returnAgainst) {
        if (input == null || input.isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        List<DeliveryNote.Item> original = isReturn ? items(returnAgainst) : List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        int idx = 0;
        for (DeliveryNote.Row row : input) {
            if (row == null || (row.soDetail() == null && row.returnOf() == null
                    && SalesLines.blank(row.itemCode()) && SalesLines.blank(row.barcode()))) {
                continue;
            }
            idx++;
            String where = "Riga " + idx + ": ";
            double qty = row.qty() == null ? 0 : row.qty();
            if (qty <= 0) {
                throw new ValidationError(where + "la quantità deve essere maggiore di zero");
            }
            Map<String, Object> r = new HashMap<>();
            r.put("idx", idx);
            r.put("so", null);
            r.put("soDetail", null);
            r.put("returnOf", null);
            r.put("remarks", SalesLines.blankToNull(row.remarks()));
            if (isReturn) {
                if (row.returnOf() == null) {
                    throw new ValidationError(where + "in un reso ogni riga viene dal DDT " + returnAgainst);
                }
                DeliveryNote.Item o = original.stream().filter(i -> i.name().equals(row.returnOf())).findFirst()
                        .orElseThrow(() -> new ValidationError(where + "la riga non è del DDT " + returnAgainst));
                if (qty > o.returnableQty() + 1e-9) {
                    throw new ValidationError(where + "di " + o.itemCode() + " si possono rendere al massimo "
                            + num(o.returnableQty()) + " " + o.uom());
                }
                copy(r, o.itemCode(), o.itemName(), qty, o.uom(), o.stockUom(), o.conversionFactor(), o.rate(),
                        o.discountPct(), o.vatRate(), o.vatNature(), o.warehouse());
                r.put("returnOf", o.name());
                r.put("so", o.salesOrder());
                r.put("soDetail", o.soDetail());
            } else if (row.soDetail() != null) {
                SoLine s = soLine(row.soDetail())
                        .orElseThrow(() -> new ValidationError(where + "la riga d'ordine non esiste più"));
                if (!s.customer().equals(customer.name())) {
                    throw new ValidationError(where + "l'ordine " + s.parent() + " è di un altro cliente");
                }
                if (!toDeliver(s.status())) {
                    throw new ValidationError(where + "l'ordine " + s.parent() + " è " + statusLabel(s.status()));
                }
                copy(r, s.itemCode(), s.itemName(), qty, s.uom(), s.stockUom(), s.conversionFactor(), s.rate(),
                        s.discountPct(), s.vatRate(), s.vatNature(), s.warehouse());
                r.put("so", s.parent());
                r.put("soDetail", s.name());
            } else {
                SalesLines.Line l = lines.line(idx, new SalesLines.Row(row.itemCode(), row.barcode(), qty, row.uom(),
                        row.rate(), row.discountPct(), row.vatRate(), row.vatNature(), null, null, null),
                        customer, warehouse, date, null);
                copy(r, l.itemCode(), l.itemName(), qty, l.uom(), l.stockUom(), l.cf(), l.rate(), l.discountPct(),
                        l.vatRate(), l.vatNature(), l.warehouse());
            }
            Item item = lines.item((String) r.get("item"));
            String batch = SalesLines.blankToNull(row.batchNo());
            if (batch != null && !Boolean.TRUE.equals(item.hasBatchNo())) {
                throw new ValidationError(where + r.get("item") + " non è gestito a lotti");
            }
            String serial = SalesLines.blankToNull(row.serialNo());
            if (serial != null && !Boolean.TRUE.equals(item.hasSerialNo())) {
                throw new ValidationError(where + r.get("item") + " non ha numeri di serie");
            }
            r.put("batch", batch);
            r.put("serial", serial);
            out.add(r);
        }
        if (out.isEmpty()) {
            throw new ValidationError("Aggiungi almeno un articolo");
        }
        return out;
    }

    private static void copy(Map<String, Object> r, String item, String itemName, double qty, String uom, String stockUom,
                             double cf, double rate, double disc, double vat, String nature, String warehouse) {
        r.put("item", item);
        r.put("itemName", itemName);
        r.put("qty", Money.qty(qty));
        r.put("uom", uom);
        r.put("stockUom", stockUom);
        r.put("cf", cf);
        r.put("stockQty", Money.qty(qty * cf));
        r.put("rate", rate);
        r.put("disc", disc);
        r.put("amount", Vat.amount(qty, rate, disc));
        r.put("vat", vat);
        r.put("nature", nature);
        r.put("wh", warehouse);
    }

    /** Riga d'ordine con i dati della testata che servono al DDT e alla fattura. */
    public record SoLine(UUID name, String parent, String customer, String status, String itemCode, String itemName,
                         double qty, String uom, String stockUom, double conversionFactor, double stockQty, double rate,
                         double discountPct, double vatRate, String vatNature, String warehouse) {
    }

    public Optional<SoLine> soLine(UUID detail) {
        return jdbc.sql("""
                        select r.name, r.parent, o.customer, o.status, r.item_code, r.item_name, r.qty::float8 as qty, r.uom,
                               r.stock_uom, r.conversion_factor::float8 as conversion_factor, r.stock_qty::float8 as stock_qty,
                               r.rate::float8 as rate, r.discount_pct::float8 as discount_pct, r.vat_rate::float8 as vat_rate,
                               r.vat_nature, r.warehouse
                        from sales_order_item r join sales_order o on o.name = r.parent where r.name = :d""")
                .param("d", detail).query(SoLine.class).optional();
    }

    @Transactional
    public void delete(String name) {
        DeliveryNote d = get(name);
        requireDraft(d);
        if (d.numbered()) {
            throw new ValidationError("Il DDT " + name + " ha già un numero: non si elimina (resterebbe un buco "
                    + "nella numerazione), si annulla");
        }
        jdbc.sql("delete from delivery_note where name = :n").param("n", name).update();
    }

    // =====================================================================
    // emissione
    // =====================================================================

    /**
     * Emissione: numero (se è la prima volta), scarico del magazzino (carico per un reso), costo
     * delle righe dal registro, stato, consegnato degli ordini. Restituisce il DDT con il nome nuovo.
     */
    @Transactional
    public DeliveryNote submit(String name, String user) {
        DeliveryNote d = get(name);
        requireDraft(d);
        customers.requireActive(d.customer());
        if (d.items().isEmpty()) {
            throw new ValidationError("Il DDT non ha righe");
        }
        if (d.postingDate().isAfter(LocalDate.now(clock))) {
            throw new ValidationError("Il DDT si emette il giorno della spedizione, non in una data futura");
        }
        Set<String> touchedOrders = new LinkedHashSet<>();
        Map<UUID, Double> returnRates = new HashMap<>();
        if (d.isReturn()) {
            DeliveryNote original = get(d.returnAgainst());
            if (!submitted(original)) {
                throw new ValidationError("Il DDT " + original.name() + " non è emesso: il reso non si registra");
            }
            for (DeliveryNote.Item i : d.items()) {
                DeliveryNote.Item o = original.items().stream().filter(x -> x.name().equals(i.returnOf())).findFirst()
                        .orElseThrow(() -> new ValidationError("Riga " + i.idx() + ": la riga del DDT reso non esiste più"));
                if (i.qty() > o.returnableQty() + 1e-9) {
                    throw new ValidationError("Riga " + i.idx() + ": di " + o.itemCode() + " si possono rendere al massimo "
                            + num(o.returnableQty()) + " " + o.uom());
                }
                returnRates.put(o.name(), o.incomingRate());
                if (o.salesOrder() != null) touchedOrders.add(o.salesOrder());
            }
        } else {
            double allowance = settings.get().overDeliveryAllowance();
            Map<UUID, Double> thisNote = new HashMap<>();
            for (DeliveryNote.Item i : d.items()) {
                if (i.soDetail() != null) thisNote.merge(i.soDetail(), i.stockQty(), Double::sum);
            }
            for (var e : thisNote.entrySet()) {
                SoLine s = soLine(e.getKey()).orElseThrow(() -> new ValidationError("Una riga d'ordine non esiste più"));
                if (!toDeliver(s.status())) {
                    throw new ValidationError("L'ordine " + s.parent() + " è " + statusLabel(s.status()));
                }
                double delivered = jdbc.sql("""
                                select (delivered_qty * conversion_factor)::float8 from sales_order_item where name = :d""")
                        .param("d", e.getKey()).query(Double.class).single();
                double max = s.stockQty() * (1 + allowance / 100);
                if (delivered + e.getValue() > max + 1e-6) {
                    double left = Math.max(s.stockQty() - delivered, 0) / s.conversionFactor();
                    throw new ValidationError("Di " + s.itemCode() + " l'ordine " + s.parent() + " chiede ancora "
                            + num(left) + " " + s.uom() + ": non si consegna di più"
                            + (allowance > 0 ? " (oltre la tolleranza del " + num(allowance) + " %)" : ""));
                }
                touchedOrders.add(s.parent());
            }
        }

        // numero definitivo: in ordine e senza buchi, all'emissione
        String number = name;
        if (!d.numbered()) {
            number = naming.next(NAMING_SERIES, d.postingDate());
            jdbc.sql("update delivery_note set name = :new where name = :old")
                    .param("new", number).param("old", name).update();
        }
        DeliveryNote numbered = get(number);

        List<SalesStock.Line> moves = new ArrayList<>();
        for (DeliveryNote.Item i : numbered.items()) {
            double rate = i.returnOf() == null ? 0 : returnRates.getOrDefault(i.returnOf(), 0.0);
            moves.add(new SalesStock.Line(i.name(), i.idx(), i.itemCode(), i.warehouse(), i.stockQty(), i.batchNo(),
                    i.serialNo(), rate));
        }
        String remarks = (d.isReturn() ? "Reso " + number + " (DDT " + d.returnAgainst() + ") di "
                : "DDT " + number + " a ") + numbered.customerName();
        SalesStock.Outcome outcome = stock.move(moves, d.isReturn(), d.postingDate(), remarks, number, null, user);
        for (SalesStock.Result r : outcome.rows()) {
            jdbc.sql("update delivery_note_item set incoming_rate = :rate, batch_detail = :bd, serial_no = :sn where name = :n")
                    .param("rate", r.incomingRate()).param("bd", r.batchDetail()).param("sn", r.serialNo())
                    .param("n", r.row()).update();
        }
        String status = numbered.billable() ? DeliveryNote.TO_BILL : DeliveryNote.COMPLETED;
        jdbc.sql("""
                        update delivery_note set status = :s, stock_entry = :se, total_cost = :cost, submitted_on = now(),
                            submitted_by = :u, modified = now(),
                            transport_start = coalesce(transport_start, :start)
                        where name = :n""")
                .param("s", status).param("se", outcome.stockEntry()).param("cost", outcome.totalCost())
                .param("u", user).param("start", OffsetDateTime.now(clock)).param("n", number).update();
        if (d.isReturn()) {
            refreshReturned(d.returnAgainst());
        }
        refreshBilling(number);
        touchedOrders.forEach(orders::updateStatus);
        return get(number);
    }

    /** Riapertura: storna il movimento e torna in bozza con il suo numero. */
    @Transactional
    public DeliveryNote reopen(String name) {
        return unsubmit(name, DeliveryNote.DRAFT);
    }

    /** Annullamento: storna il movimento; il numero resta, annullato. */
    @Transactional
    public DeliveryNote cancel(String name) {
        DeliveryNote d = get(name);
        if (d.draft()) {
            if (!d.numbered()) {
                throw new ValidationError("Il DDT è una bozza senza numero: si elimina");
            }
            jdbc.sql("update delivery_note set status = 'Cancelled', modified = now() where name = :n")
                    .param("n", name).update();
            return get(name);
        }
        return unsubmit(name, DeliveryNote.CANCELLED);
    }

    private DeliveryNote unsubmit(String name, String newStatus) {
        DeliveryNote d = get(name);
        if (!submitted(d)) {
            throw new ValidationError("Il DDT " + name + " non è emesso");
        }
        jdbc.sql("""
                        select i.name from sales_invoice_item r join sales_invoice i on i.name = r.parent
                        where r.delivery_note = :n and i.status <> 'Cancelled' limit 1""")
                .param("n", name).query(String.class).optional().ifPresent(inv -> {
                    throw new ValidationError("Il DDT " + name + " è nella fattura " + inv
                            + ": annulla o elimina prima la fattura");
                });
        jdbc.sql("select name from delivery_note where return_against = :n and status in ('To Bill', 'Completed') limit 1")
                .param("n", name).query(String.class).optional().ifPresent(ret -> {
                    throw new ValidationError("Del DDT " + name + " c'è il reso " + ret + ": annulla prima il reso");
                });
        stock.reverse(d.stockEntry());
        jdbc.sql("""
                        update delivery_note set status = :s, stock_entry = null, total_cost = 0, per_billed = 0,
                            submitted_on = null, submitted_by = null, modified = now()
                        where name = :n""")
                .param("s", newStatus).param("n", name).update();
        jdbc.sql("update delivery_note_item set incoming_rate = 0, batch_detail = null, billed_qty = 0 where parent = :n")
                .param("n", name).update();
        Set<String> touched = new LinkedHashSet<>();
        d.items().stream().map(DeliveryNote.Item::salesOrder).filter(Objects::nonNull).forEach(touched::add);
        if (d.isReturn()) {
            refreshReturned(d.returnAgainst());
        }
        touched.forEach(orders::updateStatus);
        return get(name);
    }

    // =====================================================================
    // collegamenti con resi e fatture
    // =====================================================================

    /** Reso di ogni riga = somma dei resi emessi che la richiamano. */
    void refreshReturned(String name) {
        jdbc.sql("""
                        update delivery_note_item r set returned_qty = coalesce((
                            select sum(x.qty) from delivery_note_item x join delivery_note d on d.name = x.parent
                            where x.return_of = r.name and d.is_return and d.status in ('To Bill', 'Completed')), 0)
                        where r.parent = :n""")
                .param("n", name).update();
        refreshBilling(name);
    }

    /**
     * Fatturato di ogni riga = fatture emesse (non note di credito) che la richiamano; poi
     * percentuale e stato: "da fatturare" finché resta qualcosa (al netto dei resi).
     */
    @Transactional
    public void refreshBilling(String name) {
        jdbc.sql("""
                        update delivery_note_item r set billed_qty = coalesce((
                            select sum(y.qty) from sales_invoice_item y join sales_invoice i on i.name = y.parent
                            where y.dn_detail = r.name and i.status = 'Submitted' and i.document_type <> 'TD04'), 0)
                        where r.parent = :n""")
                .param("n", name).update();
        jdbc.sql("""
                        update delivery_note d set per_billed = coalesce((
                            select round(100 * sum(least(r.billed_qty, r.qty) * r.rate * (1 - r.discount_pct / 100))
                                         / nullif(sum(r.amount), 0), 2)
                            from delivery_note_item r where r.parent = d.name), 0)
                        where d.name = :n""")
                .param("n", name).update();
        DeliveryNote d = get(name);
        if (submitted(d)) {
            String status = d.billable() && d.items().stream().anyMatch(i -> i.toBillQty() > 1e-9)
                    ? DeliveryNote.TO_BILL : DeliveryNote.COMPLETED;
            if (!status.equals(d.status())) {
                jdbc.sql("update delivery_note set status = :s, modified = now() where name = :n")
                        .param("s", status).param("n", name).update();
            }
        }
    }

    // =====================================================================
    // comuni
    // =====================================================================

    static boolean submitted(DeliveryNote d) {
        return DeliveryNote.TO_BILL.equals(d.status()) || DeliveryNote.COMPLETED.equals(d.status());
    }

    static boolean toDeliver(String orderStatus) {
        return SalesOrder.TO_DELIVER_AND_BILL.equals(orderStatus) || SalesOrder.TO_DELIVER.equals(orderStatus);
    }

    static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "Draft" -> "in bozza";
            case "To Deliver and Bill" -> "da consegnare e fatturare";
            case "To Deliver" -> "da consegnare";
            case "To Bill" -> "da fatturare";
            case "Completed" -> "evaso";
            case "Closed" -> "chiuso";
            case "Cancelled" -> "annullato";
            default -> status;
        };
    }

    static String num(double v) {
        double r = Money.qty(v);
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r).replace('.', ',');
    }

    private static String upper(String s) {
        return s == null || s.isBlank() ? null : s.strip().toUpperCase(java.util.Locale.ROOT);
    }

    private static void requireDraft(DeliveryNote d) {
        if (!d.draft()) {
            throw new ValidationError("Il DDT " + d.name() + " non è in bozza");
        }
    }
}
