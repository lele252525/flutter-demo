/*
 * Ispirato a ERPNext (erpnext/accounts/doctype/sales_invoice/sales_invoice.py: validate, on_submit,
 * on_cancel, update_stock_ledger, make_sales_return; erpnext/stock/doctype/delivery_note/
 * delivery_note.py: make_sales_invoice; erpnext/selling/doctype/sales_order/sales_order.py:
 * make_sales_invoice; erpnext/accounts/doctype/payment_entry). Copyright (c) Frappe Technologies
 * Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: regole della fatturazione dell'MVP "SGA": fattura differita TD24 dai DDT dello
 * stesso cliente e dello stesso mese (data non anteriore all'ultimo DDT), fattura immediata TD01
 * dal residuo dell'ordine che scarica il magazzino, nota di credito TD04; numerazione in ordine
 * di data all'emissione; dati obbligatori di cedente e cessionario per la fattura elettronica.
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fatture ai clienti, note di credito e incassi. */
@Service
public class SalesInvoiceService {

    public static final String INVOICE_SERIES = "FT-.YYYY.-";
    public static final String CREDIT_NOTE_SERIES = "NC-.YYYY.-";
    public static final String PAYMENT_SERIES = "ACC-REC-.YYYY.-";
    private static final String DRAFT_SERIES = SalesInvoice.DRAFT_PREFIX + ".#####";
    public static final List<String> PAYMENT_MODES = List.of("Bonifico", "Contanti", "Carta", "Assegno", "RiBa",
            "Compensazione", "Altro");
    private static final DateTimeFormatter IT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final CustomerService customers;
    private final CompanyService company;
    private final SalesOrderService orders;
    private final DeliveryNoteService deliveryNotes;
    private final SalesLines lines;
    private final SalesStock stock;
    private final SellingPrices prices;
    private final SellingSettings settings;
    private final WarehouseService warehouses;
    private final StockSettingsRepository stockSettings;
    private final NamingSeries naming;
    private final FatturaPaXml xml;
    private final Clock clock;

    public SalesInvoiceService(JdbcClient jdbc, CustomerService customers, CompanyService company,
                               SalesOrderService orders, DeliveryNoteService deliveryNotes, SalesLines lines,
                               SalesStock stock, SellingPrices prices, SellingSettings settings,
                               WarehouseService warehouses, StockSettingsRepository stockSettings, NamingSeries naming,
                               FatturaPaXml xml, Clock clock) {
        this.jdbc = jdbc;
        this.customers = customers;
        this.company = company;
        this.orders = orders;
        this.deliveryNotes = deliveryNotes;
        this.lines = lines;
        this.stock = stock;
        this.prices = prices;
        this.settings = settings;
        this.warehouses = warehouses;
        this.stockSettings = stockSettings;
        this.naming = naming;
        this.xml = xml;
        this.clock = clock;
    }

    // =====================================================================
    // lettura
    // =====================================================================

    private record Header(String name, String customer, String customerName, String documentType,
                          LocalDate postingDate, LocalDate dueDate, String paymentMode, boolean updateStock,
                          String setWarehouse, String returnAgainst, String customerPo, String status,
                          double netTotal, double totalTaxes, double grandTotal, double stampDuty,
                          double outstandingAmount, double paidAmount, double totalCost, String stockEntry,
                          String sdiFileName, OffsetDateTime sdiSentOn, String remarks, String owner) {
    }

    public Optional<SalesInvoice> find(String name) {
        return jdbc.sql("""
                        select i.name, i.customer, c.customer_name, i.document_type, i.posting_date, i.due_date,
                               i.payment_mode, i.update_stock, i.set_warehouse, i.return_against, i.customer_po, i.status,
                               i.net_total::float8 as net_total, i.total_taxes::float8 as total_taxes,
                               i.grand_total::float8 as grand_total, i.stamp_duty::float8 as stamp_duty,
                               i.outstanding_amount::float8 as outstanding_amount,
                               coalesce((select sum(p.amount) from customer_payment p where p.sales_invoice = i.name), 0)::float8
                                   as paid_amount,
                               i.total_cost::float8 as total_cost, i.stock_entry, i.sdi_file_name, i.sdi_sent_on, i.remarks,
                               i.owner
                        from sales_invoice i join customer c on c.name = i.customer where i.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> {
                    List<SalesInvoice.Item> items = items(h.name());
                    return new SalesInvoice(h.name(), h.customer(), h.customerName(), h.documentType(),
                            h.postingDate(), h.dueDate(), h.paymentMode(), h.updateStock(), h.setWarehouse(),
                            h.returnAgainst(), h.customerPo(), h.status(), h.netTotal(), h.totalTaxes(),
                            h.grandTotal(), h.stampDuty(), h.outstandingAmount(), h.paidAmount(), h.totalCost(),
                            h.stockEntry(), h.sdiFileName(), h.sdiSentOn(), h.remarks(), h.owner(), items,
                            Vat.summary(items.stream().map(x -> new Vat.Amount(x.vatRate(), x.vatNature(), x.amount()))
                                    .toList()),
                            payments(h.name()));
                });
    }

    public SalesInvoice get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Fattura", name));
    }

    List<SalesInvoice.Item> items(String parent) {
        return jdbc.sql("""
                        select r.name, r.idx, r.item_code, r.description, r.qty::float8 as qty, r.uom, r.stock_uom,
                               r.conversion_factor::float8 as conversion_factor, r.stock_qty::float8 as stock_qty,
                               r.rate::float8 as rate, r.discount_pct::float8 as discount_pct, r.amount::float8 as amount,
                               r.vat_rate::float8 as vat_rate, r.vat_nature, r.warehouse, r.sales_order, r.so_detail,
                               r.delivery_note, r.dn_detail, d.posting_date as ddt_date, r.return_of, r.batch_no,
                               r.batch_detail, r.serial_no, r.incoming_rate::float8 as incoming_rate
                        from sales_invoice_item r left join delivery_note d on d.name = r.delivery_note
                        where r.parent = :p order by r.idx""")
                .param("p", parent).query(SalesInvoice.Item.class).list();
    }

    List<SalesInvoice.Payment> payments(String invoice) {
        return jdbc.sql("""
                        select name, payment_date, amount::float8 as amount, mode_of_payment, reference, remarks
                        from customer_payment where sales_invoice = :n order by payment_date, creation""")
                .param("n", invoice).query(SalesInvoice.Payment.class).list();
    }

    /**
     * {@code status}: Draft, Submitted, Cancelled, oppure "unpaid" (da incassare), "overdue"
     * (scadute), "not_sent" (emesse e non ancora inviate allo SDI). {@code type}: TD01, TD24, TD04.
     */
    public List<SalesInvoice.Summary> list(String status, String type, String customer, int limit) {
        return jdbc.sql("""
                        select i.name, i.customer, c.customer_name, i.document_type, i.posting_date, i.due_date, i.status,
                               i.grand_total::float8 as grand_total, i.outstanding_amount::float8 as outstanding_amount,
                               (i.status = 'Submitted' and i.document_type <> 'TD04' and i.outstanding_amount > 0.005
                                and i.due_date < :today) as overdue,
                               (i.sdi_sent_on is not null) as sent,
                               (select string_agg(distinct r.delivery_note, ', ') from sales_invoice_item r
                                where r.parent = i.name and r.delivery_note is not null) as delivery_notes
                        from sales_invoice i join customer c on c.name = i.customer
                        where (cast(:status as text) is null or i.status = :status
                               or (:status = 'unpaid' and i.status = 'Submitted' and i.document_type <> 'TD04'
                                   and i.outstanding_amount > 0.005)
                               or (:status = 'overdue' and i.status = 'Submitted' and i.document_type <> 'TD04'
                                   and i.outstanding_amount > 0.005 and i.due_date < :today)
                               or (:status = 'not_sent' and i.status = 'Submitted' and i.sdi_sent_on is null))
                          and (cast(:type as text) is null or i.document_type = :type)
                          and (cast(:customer as text) is null or i.customer = :customer)
                        order by case when i.status = 'Draft' then 0 else 1 end, i.posting_date desc, i.name desc
                        limit :limit""")
                .param("status", QuotationService.blankToNull(status)).param("type", QuotationService.blankToNull(type))
                .param("customer", QuotationService.blankToNull(customer)).param("today", LocalDate.now(clock))
                .param("limit", Math.min(Math.max(limit, 1), 500))
                .query(SalesInvoice.Summary.class).list();
    }

    // =====================================================================
    // bozze
    // =====================================================================

    /** Fattura immediata (TD01) scritta a mano: articoli, servizi o righe descrittive. */
    @Transactional
    public SalesInvoice create(SalesInvoice.Form form, String owner) {
        Customer c = customers.requireActive(form.customer());
        String name = insertHeader(c, SalesInvoice.TD01, form.postingDate(), null, owner);
        save(name, form);
        return get(name);
    }

    @Transactional
    public SalesInvoice update(String name, SalesInvoice.Form form) {
        SalesInvoice i = get(name);
        requireDraft(i);
        if (!i.customer().equals(form.customer() == null ? i.customer() : form.customer().strip())
                && !SalesInvoice.TD01.equals(i.documentType())) {
            throw new ValidationError("Il cliente di una fattura differita o di una nota di credito non si cambia");
        }
        save(name, form);
        return get(name);
    }

    /**
     * Fattura differita (TD24) dai DDT emessi e da fatturare di un cliente, tutti dello stesso
     * mese. La data non può essere anteriore all'ultimo DDT.
     */
    @Transactional
    public SalesInvoice fromDeliveryNotes(List<String> names, LocalDate postingDate, String owner) {
        if (names == null || names.isEmpty()) {
            throw new ValidationError("Scegli almeno un DDT");
        }
        String customer = null;
        YearMonth month = null;
        LocalDate latest = null;
        List<SalesInvoice.Row> rows = new ArrayList<>();
        Set<String> orders = new LinkedHashSet<>();
        for (String n : new LinkedHashSet<>(names)) {
            DeliveryNote d = deliveryNotes.get(n);
            if (!DeliveryNote.TO_BILL.equals(d.status())) {
                throw new ValidationError("Il DDT " + n + " non è da fatturare");
            }
            if (customer != null && !customer.equals(d.customer())) {
                throw new ValidationError("Una fattura differita è per un solo cliente: i DDT scelti sono di clienti diversi");
            }
            YearMonth m = YearMonth.from(d.postingDate());
            if (month != null && !month.equals(m)) {
                throw new ValidationError("La fattura differita raccoglie i DDT di un solo mese: "
                        + n + " è di un altro mese");
            }
            customer = d.customer();
            month = m;
            if (latest == null || d.postingDate().isAfter(latest)) latest = d.postingDate();
            for (DeliveryNote.Item r : d.items()) {
                if (r.toBillQty() > 0) {
                    rows.add(new SalesInvoice.Row(null, null, null, r.toBillQty(), null, null, null, null, null, null,
                            r.name(), null, null, null));
                    if (r.salesOrder() != null) orders.add(r.salesOrder());
                }
            }
        }
        LocalDate date = postingDate != null ? postingDate : defaultDeferredDate(latest);
        Customer c = customers.requireActive(customer);
        String name = insertHeader(c, SalesInvoice.TD24, date, null, owner);
        save(name, new SalesInvoice.Form(customer, date, null, null, false, null, customerPo(orders), null, rows));
        return get(name);
    }

    /**
     * Riferimento d'ordine del cliente per la fattura (DatiOrdineAcquisto): si riporta quando gli ordini
     * richiamati dai DDT ne hanno uno solo; con riferimenti diversi resta da scrivere a mano.
     */
    private String customerPo(Set<String> orders) {
        if (orders.isEmpty()) {
            return null;
        }
        List<String> refs = jdbc.sql("""
                        select distinct customer_po from sales_order
                        where name in (:o) and customer_po is not null and customer_po <> ''""")
                .param("o", orders).query(String.class).list();
        return refs.size() == 1 ? refs.get(0) : null;
    }

    /** Data proposta per la differita: oggi, ma non prima dell'ultimo DDT (va emessa entro il 15 del mese dopo). */
    private LocalDate defaultDeferredDate(LocalDate latestDdt) {
        LocalDate today = LocalDate.now(clock);
        return today.isBefore(latestDdt) ? latestDdt : today;
    }

    /**
     * Fatturazione differita di un mese: una fattura TD24 in bozza per ogni cliente con DDT da
     * fatturare in quel mese. Restituisce le fatture create.
     */
    @Transactional
    public List<String> billMonth(String month, LocalDate postingDate, String owner) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(month.strip());
        } catch (RuntimeException e) {
            throw new ValidationError("Mese non valido: usa il formato 2026-12");
        }
        Map<String, List<String>> byCustomer = new LinkedHashMap<>();
        jdbc.sql("""
                        select d.customer, d.name from delivery_note d join customer c on c.name = d.customer
                        where d.status = 'To Bill' and d.posting_date >= :from and d.posting_date < :to
                          and not exists (select 1 from sales_invoice_item r join sales_invoice i on i.name = r.parent
                                          where r.delivery_note = d.name and i.status = 'Draft')
                        order by lower(c.customer_name), d.posting_date, d.name""")
                .param("from", ym.atDay(1)).param("to", ym.plusMonths(1).atDay(1))
                .query((rs, n) -> new String[]{rs.getString(1), rs.getString(2)}).list()
                .forEach(r -> byCustomer.computeIfAbsent(r[0], k -> new ArrayList<>()).add(r[1]));
        if (byCustomer.isEmpty()) {
            throw new ValidationError("Nessun DDT da fatturare in " + ym.format(DateTimeFormatter.ofPattern("MM/yyyy")));
        }
        List<String> created = new ArrayList<>();
        for (var e : byCustomer.entrySet()) {
            created.add(fromDeliveryNotes(e.getValue(), postingDate, owner).name());
        }
        return created;
    }

    /**
     * Fattura immediata accompagnatoria (TD01) di quello che resta da consegnare dell'ordine:
     * all'emissione scarica il magazzino come un DDT.
     */
    @Transactional
    public SalesInvoice fromSalesOrder(String orderName, String owner) {
        SalesOrder o = orders.get(orderName);
        if (!o.toDeliver()) {
            throw new ValidationError("L'ordine " + orderName + " non ha niente da consegnare: i DDT emessi si "
                    + "fatturano con la fattura differita");
        }
        List<SalesInvoice.Row> rows = new ArrayList<>();
        for (SalesOrder.Item i : o.items()) {
            double qty = Math.min(i.pendingQty(), i.toBillQty());
            if (qty > 0) {
                rows.add(new SalesInvoice.Row(null, null, null, qty, null, null, null, null, null, i.name(), null, null,
                        null, null));
            }
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Dell'ordine " + orderName + " non resta niente da fatturare");
        }
        Customer c = customers.requireActive(o.customer());
        LocalDate today = LocalDate.now(clock);
        String name = insertHeader(c, SalesInvoice.TD01, today, null, owner);
        save(name, new SalesInvoice.Form(o.customer(), today, null, null, true, o.setWarehouse(), o.customerPo(), null,
                rows));
        return get(name);
    }

    /** Nota di credito (TD04) in bozza con quello che resta da stornare della fattura. */
    @Transactional
    public SalesInvoice creditNote(String invoiceName, String owner) {
        SalesInvoice original = get(invoiceName);
        if (original.creditNote()) {
            throw new ValidationError(invoiceName + " è già una nota di credito");
        }
        if (!original.submitted()) {
            throw new ValidationError("Si storna solo una fattura emessa");
        }
        Map<UUID, Double> credited = creditedQty(invoiceName, null);
        List<SalesInvoice.Row> rows = new ArrayList<>();
        for (SalesInvoice.Item i : original.items()) {
            double left = Money.qty(i.qty() - credited.getOrDefault(i.name(), 0.0));
            if (left > 0) {
                rows.add(new SalesInvoice.Row(null, null, null, left, null, null, null, null, null, null, null, i.name(),
                        null, null));
            }
        }
        if (rows.isEmpty()) {
            throw new ValidationError("La fattura " + invoiceName + " è già stornata per intero");
        }
        Customer c = customers.requireActive(original.customer());
        LocalDate today = LocalDate.now(clock);
        String name = insertHeader(c, SalesInvoice.TD04, today, invoiceName, owner);
        save(name, new SalesInvoice.Form(original.customer(), today, null, original.paymentMode(), false, null, null,
                "Storno della fattura " + invoiceName + " del " + original.postingDate().format(IT_DATE), rows));
        return get(name);
    }

    private String insertHeader(Customer c, String type, LocalDate date, String returnAgainst, String owner) {
        LocalDate d = date == null ? LocalDate.now(clock) : date;
        String name = naming.next(DRAFT_SERIES, d);
        jdbc.sql("""
                        insert into sales_invoice (name, customer, document_type, posting_date, due_date, payment_mode,
                            return_against, owner)
                        values (:n, :c, :t, :d, :d, :m, :r, :o)""")
                .param("n", name).param("c", c.name()).param("t", type).param("d", d)
                .param("m", c.paymentMode() == null ? settings.get().defaultPaymentMode() : c.paymentMode())
                .param("r", returnAgainst).param("o", owner).update();
        return name;
    }

    private void save(String name, SalesInvoice.Form f) {
        SalesInvoice current = get(name);
        String type = current.documentType();
        Customer customer = customers.requireActive(f.customer() == null ? current.customer() : f.customer());
        LocalDate date = f.postingDate() == null ? current.postingDate() : f.postingDate();
        if (current.numbered() && date.getYear() != current.postingDate().getYear()) {
            throw new ValidationError("La fattura ha già il numero " + name + ": la data deve restare nell'anno "
                    + current.postingDate().getYear());
        }
        LocalDate due = f.dueDate() == null ? customers.dueDate(customer, date) : f.dueDate();
        if (due.isBefore(date)) {
            throw new ValidationError("La scadenza non può essere prima della data della fattura");
        }
        String mode = QuotationService.blankToNull(f.paymentMode());
        if (mode == null) mode = customer.paymentMode() == null ? settings.get().defaultPaymentMode() : customer.paymentMode();
        mode = mode.toUpperCase(Locale.ROOT);
        if (!Customer.PAYMENT_MODES.containsKey(mode)) {
            throw new ValidationError("Modalità di pagamento non valida: " + mode);
        }
        boolean updateStock = SalesInvoice.TD01.equals(type) && Boolean.TRUE.equals(f.updateStock());
        String warehouse = null;
        if (updateStock) {
            warehouse = QuotationService.blankToNull(f.setWarehouse());
            if (warehouse == null) warehouse = stockSettings.get().defaultWarehouse();
            if (warehouse == null) {
                throw new ValidationError("Indica il magazzino da cui parte la merce");
            }
            warehouses.validateForTransaction(warehouse);
        }

        List<Map<String, Object>> rows = validateRows(f.items(), type, customer, current.returnAgainst(), name,
                warehouse, date);
        if (SalesInvoice.TD24.equals(type)) {
            LocalDate latest = rows.stream().map(r -> (LocalDate) r.get("ddtDate")).filter(Objects::nonNull)
                    .max(LocalDate::compareTo).orElse(date);
            if (date.isBefore(latest)) {
                throw new ValidationError("La fattura differita non può avere una data anteriore all'ultimo DDT ("
                        + latest.format(IT_DATE) + ")");
            }
            Set<YearMonth> months = new LinkedHashSet<>();
            rows.forEach(r -> months.add(YearMonth.from((LocalDate) r.get("ddtDate"))));
            if (months.size() > 1) {
                throw new ValidationError("La fattura differita raccoglie i DDT di un solo mese");
            }
        }
        List<Vat.Amount> amounts = rows.stream()
                .map(r -> new Vat.Amount((double) r.get("vat"), (String) r.get("nature"), (double) r.get("amount")))
                .toList();
        List<Vat.Line> summary = Vat.summary(amounts);
        double net = Money.eur(rows.stream().mapToDouble(r -> (double) r.get("amount")).sum());
        double taxes = Money.eur(summary.stream().mapToDouble(Vat.Line::tax).sum());
        double stamp = Vat.stampDuty(summary);

        jdbc.sql("""
                        update sales_invoice set customer = :c, posting_date = :d, due_date = :due, payment_mode = :m,
                            update_stock = :us, set_warehouse = :w, customer_po = :po, remarks = :r, net_total = :net,
                            total_taxes = :tax, grand_total = :net + :tax, stamp_duty = :stamp, modified = now()
                        where name = :n""")
                .param("n", name).param("c", customer.name()).param("d", date).param("due", due).param("m", mode)
                .param("us", updateStock).param("w", warehouse)
                .param("po", CustomerService.clean(f.customerPo(), 140)).param("r", CustomerService.clean(f.remarks(), 4000))
                .param("net", net).param("tax", taxes).param("stamp", stamp).update();
        jdbc.sql("delete from sales_invoice_item where parent = :p").param("p", name).update();
        for (Map<String, Object> r : rows) {
            jdbc.sql("""
                            insert into sales_invoice_item (parent, idx, item_code, description, qty, uom, stock_uom,
                                conversion_factor, stock_qty, rate, discount_pct, amount, vat_rate, vat_nature, warehouse,
                                sales_order, so_detail, delivery_note, dn_detail, return_of, batch_no, batch_detail,
                                serial_no, incoming_rate)
                            values (:p, :idx, :item, :description, :qty, :uom, :stockUom, :cf, :stockQty, :rate, :disc,
                                :amount, :vat, :nature, :wh, :so, :soDetail, :dn, :dnDetail, :returnOf, :batch,
                                :batchDetail, :serial, :cost)""")
                    .params(r).param("p", name).update();
        }
    }

    private List<Map<String, Object>> validateRows(List<SalesInvoice.Row> input, String type, Customer customer,
                                                   String returnAgainst, String self, String warehouse, LocalDate date) {
        if (input == null || input.isEmpty()) {
            throw new ValidationError("Aggiungi almeno una riga");
        }
        double allowance = settings.get().overDeliveryAllowance();
        List<SalesInvoice.Item> original = returnAgainst == null ? List.of() : items(returnAgainst);
        Map<UUID, Double> credited = returnAgainst == null ? Map.of() : creditedQty(returnAgainst, self);
        List<Map<String, Object>> out = new ArrayList<>();
        int idx = 0;
        for (SalesInvoice.Row row : input) {
            if (row == null || (row.soDetail() == null && row.dnDetail() == null && row.returnOf() == null
                    && SalesLines.blank(row.itemCode()) && SalesLines.blank(row.barcode())
                    && SalesLines.blank(row.description()))) {
                continue;
            }
            idx++;
            String where = "Riga " + idx + ": ";
            double qty = row.qty() == null ? 0 : row.qty();
            if (qty <= 0) {
                throw new ValidationError(where + "la quantità deve essere maggiore di zero");
            }
            Map<String, Object> r = new HashMap<>();
            for (String k : new String[]{"so", "soDetail", "dn", "dnDetail", "returnOf", "batch", "serial", "ddtDate",
                    "wh", "uom", "stockUom", "item", "batchDetail"}) {
                r.put(k, null);
            }
            r.put("idx", idx);
            r.put("cost", 0.0);
            if (SalesInvoice.TD04.equals(type) && row.returnOf() != null) {
                SalesInvoice.Item o = original.stream().filter(i -> i.name().equals(row.returnOf())).findFirst()
                        .orElseThrow(() -> new ValidationError(where + "la riga non è della fattura " + returnAgainst));
                double left = Money.qty(o.qty() - credited.getOrDefault(o.name(), 0.0));
                if (qty > left + 1e-9) {
                    throw new ValidationError(where + "della riga \"" + o.description() + "\" si possono stornare al massimo "
                            + DeliveryNoteService.num(left));
                }
                double rate = row.rate() == null ? o.rate() : row.rate();
                if (rate > o.rate() + 1e-9) {
                    throw new ValidationError(where + "lo storno non può avere un prezzo più alto della fattura");
                }
                fill(r, o.itemCode(), o.description(), qty, o.uom(), o.stockUom(), o.conversionFactor(), rate,
                        o.discountPct(), o.vatRate(), o.vatNature());
                r.put("returnOf", o.name());
                r.put("so", o.salesOrder());
                r.put("soDetail", o.soDetail());
                r.put("dn", o.deliveryNote());
                r.put("dnDetail", o.dnDetail());
                r.put("cost", o.incomingRate());
            } else if (row.dnDetail() != null) {
                if (!SalesInvoice.TD24.equals(type)) {
                    throw new ValidationError(where + "le righe dei DDT si fatturano con la fattura differita");
                }
                DnLine d = dnLine(row.dnDetail())
                        .orElseThrow(() -> new ValidationError(where + "la riga del DDT non esiste più"));
                if (!d.customer().equals(customer.name())) {
                    throw new ValidationError(where + "il DDT " + d.parent() + " è di un altro cliente");
                }
                if (!DeliveryNote.TO_BILL.equals(d.status())) {
                    throw new ValidationError(where + "il DDT " + d.parent() + " non è da fatturare");
                }
                double left = Money.qty(d.qty() - d.returnedQty() - billedQtyExcept(d.name(), self));
                if (qty > left + 1e-9) {
                    throw new ValidationError(where + "di " + d.itemCode() + " del DDT " + d.parent()
                            + " restano da fatturare " + DeliveryNoteService.num(left) + " " + d.uom());
                }
                fill(r, d.itemCode(), description(d.itemCode(), d.itemName(), row.description()), qty, d.uom(),
                        d.stockUom(), d.conversionFactor(), row.rate() == null ? d.rate() : row.rate(),
                        row.discountPct() == null ? d.discountPct() : row.discountPct(),
                        row.vatRate() == null ? d.vatRate() : row.vatRate(),
                        row.vatRate() == null ? d.vatNature() : row.vatNature());
                r.put("dn", d.parent());
                r.put("dnDetail", d.name());
                r.put("so", d.salesOrder());
                r.put("soDetail", d.soDetail());
                r.put("ddtDate", d.postingDate());
                r.put("batch", d.batchNo());
                r.put("batchDetail", d.batchDetail());
                r.put("serial", d.serialNo());
                r.put("cost", d.incomingRate());
            } else if (SalesInvoice.TD24.equals(type)) {
                throw new ValidationError(where + "la fattura differita contiene solo righe dei DDT");
            } else if (row.soDetail() != null) {
                DeliveryNoteService.SoLine s = deliveryNotes.soLine(row.soDetail())
                        .orElseThrow(() -> new ValidationError(where + "la riga d'ordine non esiste più"));
                if (!s.customer().equals(customer.name())) {
                    throw new ValidationError(where + "l'ordine " + s.parent() + " è di un altro cliente");
                }
                if (!SalesOrder.TO_DELIVER_AND_BILL.equals(s.status()) && !SalesOrder.TO_DELIVER.equals(s.status())
                        && !SalesOrder.TO_BILL.equals(s.status())) {
                    throw new ValidationError(where + "l'ordine " + s.parent() + " è "
                            + DeliveryNoteService.statusLabel(s.status()));
                }
                double billed = jdbc.sql("select billed_qty::float8 from sales_order_item where name = :d")
                        .param("d", s.name()).query(Double.class).single();
                double max = s.qty() * (1 + allowance / 100);
                if (billed + qty > max + 1e-6) {
                    throw new ValidationError(where + "di " + s.itemCode() + " l'ordine " + s.parent()
                            + " ha ancora da fatturare " + DeliveryNoteService.num(Math.max(s.qty() - billed, 0)) + " "
                            + s.uom());
                }
                fill(r, s.itemCode(), description(s.itemCode(), s.itemName(), row.description()), qty, s.uom(),
                        s.stockUom(), s.conversionFactor(), row.rate() == null ? s.rate() : row.rate(),
                        row.discountPct() == null ? s.discountPct() : row.discountPct(),
                        row.vatRate() == null ? s.vatRate() : row.vatRate(),
                        row.vatRate() == null ? s.vatNature() : row.vatNature());
                r.put("so", s.parent());
                r.put("soDetail", s.name());
                if (warehouse != null) r.put("wh", s.warehouse());
            } else if (!SalesLines.blank(row.itemCode()) || !SalesLines.blank(row.barcode())) {
                SalesLines.Line l = lines.line(idx, new SalesLines.Row(row.itemCode(), row.barcode(), qty, row.uom(),
                        row.rate(), row.discountPct(), row.vatRate(), row.vatNature(), null, null, null),
                        customer, warehouse, date, null);
                fill(r, l.itemCode(), description(l.itemCode(), l.itemName(), row.description()), qty, l.uom(),
                        l.stockUom(), l.cf(), l.rate(), l.discountPct(), l.vatRate(), l.vatNature());
                r.put("wh", l.warehouse());
            } else {
                // riga descrittiva: spese di trasporto, servizi, abbuoni
                if (row.rate() == null) {
                    throw new ValidationError(where + "indica il prezzo");
                }
                double vat = row.vatRate() == null ? settings.get().defaultVatRate() : row.vatRate();
                fill(r, null, row.description().strip(), qty, null, null, 1, row.rate(),
                        row.discountPct() == null ? 0 : row.discountPct(), vat, row.vatNature());
            }
            if ((double) r.get("rate") < 0) {
                throw new ValidationError(where + "il prezzo non può essere negativo");
            }
            double disc = (double) r.get("disc");
            if (disc < 0 || disc > 100) {
                throw new ValidationError(where + "lo sconto va da 0 a 100 %");
            }
            r.put("nature", Vat.nature(where, (double) r.get("vat"), (String) r.get("nature")));
            String description = (String) r.get("description");
            if (description.length() > 1000) {
                throw new ValidationError(where + "la descrizione supera i 1000 caratteri");
            }
            if (r.get("item") != null && r.get("dnDetail") == null && r.get("returnOf") == null) {
                Item item = lines.item((String) r.get("item"));
                String batch = SalesLines.blankToNull(row.batchNo());
                String serial = SalesLines.blankToNull(row.serialNo());
                if (batch != null && !Boolean.TRUE.equals(item.hasBatchNo())) {
                    throw new ValidationError(where + item.itemCode() + " non è gestito a lotti");
                }
                if (serial != null && !Boolean.TRUE.equals(item.hasSerialNo())) {
                    throw new ValidationError(where + item.itemCode() + " non ha numeri di serie");
                }
                r.put("batch", batch);
                r.put("serial", serial);
                if (warehouse == null) r.put("wh", null);
            }
            out.add(r);
        }
        if (out.isEmpty()) {
            throw new ValidationError("Aggiungi almeno una riga");
        }
        return out;
    }

    private static String description(String code, String itemName, String requested) {
        String d = SalesLines.blankToNull(requested);
        if (d != null) return d;
        return itemName == null || itemName.isBlank() ? code : itemName;
    }

    private static void fill(Map<String, Object> r, String item, String description, double qty, String uom,
                             String stockUom, double cf, double rate, double disc, double vat, String nature) {
        r.put("item", item);
        r.put("description", description);
        r.put("qty", Money.qty(qty));
        r.put("uom", uom);
        r.put("stockUom", stockUom);
        r.put("cf", cf);
        r.put("stockQty", Money.qty(qty * cf));
        r.put("rate", Money.rate(rate));
        r.put("disc", disc);
        r.put("amount", Vat.amount(qty, rate, disc));
        r.put("vat", vat);
        r.put("nature", nature);
    }

    record DnLine(UUID name, String parent, String customer, String status, LocalDate postingDate, String itemCode,
                  String itemName, double qty, String uom, String stockUom, double conversionFactor, double rate,
                  double discountPct, double vatRate, String vatNature, double returnedQty, String salesOrder,
                  UUID soDetail, String batchNo, String batchDetail, String serialNo, double incomingRate) {
    }

    private Optional<DnLine> dnLine(UUID detail) {
        return jdbc.sql("""
                        select r.name, r.parent, d.customer, d.status, d.posting_date, r.item_code, r.item_name,
                               r.qty::float8 as qty, r.uom, r.stock_uom, r.conversion_factor::float8 as conversion_factor,
                               r.rate::float8 as rate, r.discount_pct::float8 as discount_pct, r.vat_rate::float8 as vat_rate,
                               r.vat_nature, r.returned_qty::float8 as returned_qty, r.sales_order, r.so_detail,
                               r.batch_no, r.batch_detail, r.serial_no,
                               r.incoming_rate::float8 as incoming_rate
                        from delivery_note_item r join delivery_note d on d.name = r.parent where r.name = :d""")
                .param("d", detail).query(DnLine.class).optional();
    }

    /** Fatturato di una riga di DDT dalle altre fatture (anche in bozza), esclusa questa. */
    private double billedQtyExcept(UUID dnDetail, String self) {
        return jdbc.sql("""
                        select coalesce(sum(y.qty), 0)::float8 from sales_invoice_item y join sales_invoice i on i.name = y.parent
                        where y.dn_detail = :d and i.name <> :self and i.status <> 'Cancelled' and i.document_type <> 'TD04'""")
                .param("d", dnDetail).param("self", self).query(Double.class).single();
    }

    /** Già stornato di ogni riga della fattura dalle note di credito non annullate, esclusa {@code except}. */
    private Map<UUID, Double> creditedQty(String invoice, String except) {
        Map<UUID, Double> map = new HashMap<>();
        jdbc.sql("""
                        select y.return_of, sum(y.qty)::float8 from sales_invoice_item y join sales_invoice i on i.name = y.parent
                        where i.return_against = :inv and i.status <> 'Cancelled' and i.name <> :except
                          and y.return_of is not null
                        group by y.return_of""")
                .param("inv", invoice).param("except", except == null ? "" : except)
                .query((rs, n) -> Map.entry(rs.getObject(1, UUID.class), rs.getDouble(2))).list()
                .forEach(e -> map.put(e.getKey(), e.getValue()));
        return map;
    }

    @Transactional
    public void delete(String name) {
        SalesInvoice i = get(name);
        requireDraft(i);
        if (i.numbered()) {
            throw new ValidationError("La fattura " + name + " ha già un numero: non si elimina (resterebbe un buco "
                    + "nella numerazione), si annulla");
        }
        jdbc.sql("delete from sales_invoice where name = :n").param("n", name).update();
    }

    // =====================================================================
    // emissione
    // =====================================================================

    /**
     * Emissione: controlli della fattura elettronica, numero in ordine di data, scarico del
     * magazzino se accompagnatoria, costo per il margine, residuo, DDT e ordini aggiornati.
     */
    @Transactional
    public SalesInvoice submit(String name, String user) {
        SalesInvoice inv = get(name);
        requireDraft(inv);
        if (inv.items().isEmpty()) {
            throw new ValidationError("La fattura non ha righe");
        }
        if (inv.grandTotal() <= 0 && !inv.creditNote()) {
            throw new ValidationError("Il totale della fattura deve essere maggiore di zero");
        }
        if (inv.postingDate().isAfter(LocalDate.now(clock))) {
            throw new ValidationError("La fattura non può avere una data futura");
        }
        List<String> missing = company.get().missingForInvoice();
        if (!missing.isEmpty()) {
            throw new ValidationError("Per emettere fatture completa i dati dell'azienda nelle impostazioni: "
                    + String.join(", ", missing));
        }
        Customer customer = customers.requireActive(inv.customer());
        List<String> customerMissing = missingForInvoice(customer);
        if (!customerMissing.isEmpty()) {
            throw new ValidationError("Per la fattura elettronica completa l'anagrafica di " + customer.customerName()
                    + ": " + String.join(", ", customerMissing));
        }
        if (inv.creditNote()) {
            SalesInvoice original = get(inv.returnAgainst());
            if (!original.submitted()) {
                throw new ValidationError("La fattura " + original.name() + " non è emessa: la nota di credito non si emette");
            }
        }
        // rilettura dei vincoli con i dati di adesso (altre fatture emesse nel frattempo)
        save(name, formOf(inv));
        inv = get(name);

        String series = inv.creditNote() ? CREDIT_NOTE_SERIES : INVOICE_SERIES;
        String prefix = inv.creditNote() ? "NC-" : "FT-";
        String number = name;
        if (!inv.numbered()) {
            LocalDate lastDate = jdbc.sql("""
                            select max(posting_date) from sales_invoice
                            where name like :prefix and extract(year from posting_date) = :y""")
                    .param("prefix", prefix + inv.postingDate().getYear() + "-%").param("y", inv.postingDate().getYear())
                    .query(LocalDate.class).optional().orElse(null);
            if (lastDate != null && inv.postingDate().isBefore(lastDate)) {
                throw new ValidationError("Le fatture si numerano in ordine di data: l'ultima emessa è del "
                        + lastDate.format(IT_DATE) + ", questa non può essere anteriore");
            }
            number = naming.next(series, inv.postingDate());
            jdbc.sql("update sales_invoice set name = :new where name = :old")
                    .param("new", number).param("old", name).update();
            inv = get(number);
        }

        String stockEntry = null;
        double totalCost = 0;
        if (inv.updateStock()) {
            List<SalesStock.Line> moves = new ArrayList<>();
            for (SalesInvoice.Item i : inv.items()) {
                if (i.itemCode() != null) {
                    moves.add(new SalesStock.Line(i.name(), i.idx(), i.itemCode(), i.warehouse(), i.stockQty(),
                            i.batchNo(), i.serialNo(), 0));
                }
            }
            SalesStock.Outcome outcome = stock.move(moves, false, inv.postingDate(),
                    "Fattura accompagnatoria " + number + " a " + inv.customerName(), null, number, user);
            stockEntry = outcome.stockEntry();
            for (SalesStock.Result r : outcome.rows()) {
                jdbc.sql("update sales_invoice_item set incoming_rate = :rate, batch_detail = :bd, serial_no = :sn where name = :n")
                        .param("rate", r.incomingRate()).param("bd", r.batchDetail()).param("sn", r.serialNo())
                        .param("n", r.row()).update();
            }
        } else {
            // costo per il margine: dal DDT o dalla fattura stornata, altrimenti il costo medio di adesso
            for (SalesInvoice.Item i : inv.items()) {
                if (i.itemCode() != null && i.dnDetail() == null && i.returnOf() == null && stock.isStockItem(i.itemCode())) {
                    double cost = prices.cost(i.itemCode(), lines.item(i.itemCode()));
                    jdbc.sql("update sales_invoice_item set incoming_rate = :rate where name = :n")
                            .param("rate", Money.rate(cost)).param("n", i.name()).update();
                }
            }
        }
        totalCost = jdbc.sql("select coalesce(sum(stock_qty * incoming_rate), 0)::float8 from sales_invoice_item where parent = :n")
                .param("n", number).query(Double.class).single();
        jdbc.sql("""
                        update sales_invoice set status = 'Submitted', stock_entry = :se, total_cost = :cost,
                            submitted_on = now(), submitted_by = :u, modified = now()
                        where name = :n""")
                .param("se", stockEntry).param("cost", Money.eur(totalCost)).param("u", user).param("n", number).update();
        afterChange(get(number));
        return get(number);
    }

    /** Il modulo che ricrea le righe di una bozza così com'è (per ricontrollarla). */
    private static SalesInvoice.Form formOf(SalesInvoice i) {
        List<SalesInvoice.Row> rows = i.items().stream()
                .map(x -> new SalesInvoice.Row(x.itemCode(), null, x.description(), x.qty(), x.uom(), x.rate(),
                        x.discountPct(), x.vatRate(), x.vatNature(), x.soDetail(), x.dnDetail(), x.returnOf(),
                        x.dnDetail() == null ? x.batchNo() : null, x.dnDetail() == null ? x.serialNo() : null))
                .toList();
        return new SalesInvoice.Form(i.customer(), i.postingDate(), i.dueDate(), i.paymentMode(), i.updateStock(),
                i.setWarehouse(), i.customerPo(), i.remarks(), rows);
    }

    /** Dati del cliente obbligatori nella fattura elettronica (CessionarioCommittente). */
    public static List<String> missingForInvoice(Customer c) {
        List<String> missing = new ArrayList<>();
        if (c.taxId() == null && c.fiscalCode() == null) missing.add("partita IVA o codice fiscale");
        if (c.addressLine() == null) missing.add("indirizzo");
        if (c.city() == null) missing.add("comune");
        if ("IT".equals(c.country()) && (c.pincode() == null || !c.pincode().matches("\\d{5}"))) missing.add("CAP");
        return missing;
    }

    /** Riapertura: torna in bozza con il suo numero, finché non è inviata allo SDI e non ha incassi. */
    @Transactional
    public SalesInvoice reopen(String name) {
        return unsubmit(name, SalesInvoice.DRAFT);
    }

    /** Annullamento: il numero resta, annullato. Dopo l'invio allo SDI serve una nota di credito. */
    @Transactional
    public SalesInvoice cancel(String name) {
        SalesInvoice i = get(name);
        if (i.draft()) {
            if (!i.numbered()) {
                throw new ValidationError("La fattura è una bozza senza numero: si elimina");
            }
            jdbc.sql("update sales_invoice set status = 'Cancelled', modified = now() where name = :n")
                    .param("n", name).update();
            return get(name);
        }
        return unsubmit(name, SalesInvoice.CANCELLED);
    }

    private SalesInvoice unsubmit(String name, String newStatus) {
        SalesInvoice i = get(name);
        if (!i.submitted()) {
            throw new ValidationError("La fattura " + name + " non è emessa");
        }
        if (i.sdiSentOn() != null) {
            throw new ValidationError("La fattura " + name + " è già stata inviata allo SDI: non si modifica più, "
                    + "si storna con una nota di credito");
        }
        if (!i.payments().isEmpty()) {
            throw new ValidationError("Sulla fattura " + name + " ci sono incassi: eliminali prima");
        }
        jdbc.sql("select name from sales_invoice where return_against = :n and status <> 'Cancelled' limit 1")
                .param("n", name).query(String.class).optional().ifPresent(nc -> {
                    throw new ValidationError("La fattura " + name + " è stornata dalla nota di credito " + nc
                            + ": annulla prima quella");
                });
        stock.reverse(i.stockEntry());
        jdbc.sql("""
                        update sales_invoice set status = :s, stock_entry = null, total_cost = 0, outstanding_amount = 0,
                            submitted_on = null, submitted_by = null, modified = now()
                        where name = :n""")
                .param("s", newStatus).param("n", name).update();
        if (i.updateStock()) {
            jdbc.sql("update sales_invoice_item set incoming_rate = 0, batch_detail = null where parent = :n")
                    .param("n", name).update();
        }
        afterChange(i);
        return get(name);
    }

    /** Dopo emissione o storno: DDT, ordini e residuo della fattura rettificata. */
    private void afterChange(SalesInvoice i) {
        refreshOutstanding(i.name());
        if (i.returnAgainst() != null) refreshOutstanding(i.returnAgainst());
        i.items().stream().map(SalesInvoice.Item::deliveryNote).filter(Objects::nonNull).distinct()
                .forEach(deliveryNotes::refreshBilling);
        i.items().stream().map(SalesInvoice.Item::salesOrder).filter(Objects::nonNull).distinct()
                .forEach(orders::updateStatus);
    }

    /** Residuo = totale − incassi − note di credito emesse (negativo: il cliente è a credito). */
    void refreshOutstanding(String name) {
        jdbc.sql("""
                        update sales_invoice i set outstanding_amount = case
                            when i.status <> 'Submitted' or i.document_type = 'TD04' then 0
                            else i.grand_total
                                 - coalesce((select sum(p.amount) from customer_payment p where p.sales_invoice = i.name), 0)
                                 - coalesce((select sum(n.grand_total) from sales_invoice n
                                             where n.return_against = i.name and n.status = 'Submitted'), 0)
                            end
                        where i.name = :n""")
                .param("n", name).update();
    }

    /** Segna la fattura come inviata allo SDI: da quel momento non si riapre più. */
    @Transactional
    public SalesInvoice markSent(String name, boolean sent) {
        SalesInvoice i = get(name);
        if (!i.submitted()) {
            throw new ValidationError("Si invia allo SDI solo una fattura emessa");
        }
        jdbc.sql("update sales_invoice set sdi_sent_on = case when :s then coalesce(sdi_sent_on, now()) end, "
                        + "modified = now() where name = :n")
                .param("s", sent).param("n", name).update();
        return get(name);
    }

    /** Il nome del file XML, assegnato la prima volta: IT + partita IVA + progressivo d'invio. */
    @Transactional
    public String fileName(String name) {
        SalesInvoice i = get(name);
        if (i.sdiFileName() != null) return i.sdiFileName();
        Company c = company.get();
        String file = c.country() + c.taxId() + "_" + company.nextSdiProgressive() + ".xml";
        jdbc.sql("update sales_invoice set sdi_file_name = :f where name = :n").param("f", file).param("n", name).update();
        return file;
    }

    /** Il file XML della fattura elettronica e il suo nome. */
    public record XmlFile(String fileName, String content) {
    }

    @Transactional
    public XmlFile xml(String name) {
        SalesInvoice i = get(name);
        if (!i.submitted()) {
            throw new ValidationError("Il file XML si genera per le fatture emesse");
        }
        String file = fileName(name);
        String progressive = file.substring(file.indexOf('_') + 1, file.lastIndexOf('.'));
        SalesInvoice original = i.returnAgainst() == null ? null : get(i.returnAgainst());
        return new XmlFile(file, xml.build(get(name), progressive, original));
    }

    // =====================================================================
    // incassi
    // =====================================================================

    @Transactional
    public SalesInvoice addPayment(String invoiceName, SalesInvoice.PaymentForm f, String owner) {
        SalesInvoice i = get(invoiceName);
        if (!i.submitted() || i.creditNote()) {
            throw new ValidationError("Gli incassi si registrano sulle fatture emesse");
        }
        double amount = f.amount() == null ? i.outstandingAmount() : Money.eur(f.amount());
        if (amount == 0) {
            throw new ValidationError("Indica l'importo incassato");
        }
        if (amount > 0 && amount > i.outstandingAmount() + 0.005) {
            throw new ValidationError(String.format(Locale.ITALY, "Della fattura restano da incassare %,.2f €",
                    Math.max(i.outstandingAmount(), 0)));
        }
        if (amount < 0 && -amount > -i.outstandingAmount() + 0.005) {
            throw new ValidationError(String.format(Locale.ITALY,
                    "Un rimborso (importo negativo) è possibile solo se il cliente è a credito: %,.2f €",
                    Math.max(-i.outstandingAmount(), 0)));
        }
        LocalDate date = f.paymentDate() == null ? LocalDate.now(clock) : f.paymentDate();
        if (date.isBefore(i.postingDate())) {
            throw new ValidationError("L'incasso non può essere prima della fattura");
        }
        if (date.isAfter(LocalDate.now(clock))) {
            throw new ValidationError("L'incasso non può avere una data futura");
        }
        String mode = SalesLines.blankToNull(f.modeOfPayment()) == null ? "Bonifico" : f.modeOfPayment().strip();
        if (!PAYMENT_MODES.contains(mode)) {
            throw new ValidationError("Modo di pagamento non valido: " + mode);
        }
        jdbc.sql("""
                        insert into customer_payment (name, sales_invoice, customer, payment_date, amount, mode_of_payment,
                            reference, remarks, owner)
                        values (:n, :i, :c, :d, :a, :m, :ref, :r, :o)""")
                .param("n", naming.next(PAYMENT_SERIES, date)).param("i", invoiceName).param("c", i.customer())
                .param("d", date).param("a", amount).param("m", mode)
                .param("ref", CustomerService.clean(f.reference(), 140)).param("r", CustomerService.clean(f.remarks(), 500))
                .param("o", owner).update();
        refreshOutstanding(invoiceName);
        return get(invoiceName);
    }

    @Transactional
    public SalesInvoice deletePayment(String paymentName) {
        String invoice = jdbc.sql("select sales_invoice from customer_payment where name = :n").param("n", paymentName)
                .query(String.class).optional().orElseThrow(() -> new DocumentNotFound("Incasso", paymentName));
        jdbc.sql("delete from customer_payment where name = :n").param("n", paymentName).update();
        refreshOutstanding(invoice);
        return get(invoice);
    }

    // =====================================================================
    // comuni
    // =====================================================================

    public static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case SalesInvoice.DRAFT -> "in bozza";
            case SalesInvoice.SUBMITTED -> "emessa";
            case SalesInvoice.CANCELLED -> "annullata";
            default -> status;
        };
    }

    private static void requireDraft(SalesInvoice i) {
        if (!i.draft()) {
            throw new ValidationError("La fattura " + i.name() + " non è in bozza");
        }
    }

}
