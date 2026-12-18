package it.appnegozi.shop.erp.api;

import it.appnegozi.shop.erp.selling.Company;
import it.appnegozi.shop.erp.selling.CompanyService;
import it.appnegozi.shop.erp.selling.Customer;
import it.appnegozi.shop.erp.selling.CustomerService;
import it.appnegozi.shop.erp.selling.DeliveryNote;
import it.appnegozi.shop.erp.selling.DeliveryNoteService;
import it.appnegozi.shop.erp.selling.Quotation;
import it.appnegozi.shop.erp.selling.QuotationService;
import it.appnegozi.shop.erp.selling.SalesInvoice;
import it.appnegozi.shop.erp.selling.SalesInvoiceService;
import it.appnegozi.shop.erp.selling.SalesOrder;
import it.appnegozi.shop.erp.selling.SalesOrderService;
import it.appnegozi.shop.erp.selling.SalesReports;
import it.appnegozi.shop.erp.selling.SellingPrices;
import it.appnegozi.shop.erp.selling.SellingSettings;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API delle vendite: clienti, offerte, ordini, DDT e resi, fatture con note di credito e incassi,
 * fattura elettronica, report. Fatture, incassi, crediti, annullamenti e dati dell'azienda sono
 * del titolare; i commessi preparano offerte, ordini e DDT.
 */
@RestController
@RequestMapping("/api/manage/erp")
public class SellingController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final CompanyService company;
    private final SellingSettings settings;
    private final CustomerService customers;
    private final SellingPrices prices;
    private final QuotationService quotations;
    private final SalesOrderService orders;
    private final DeliveryNoteService deliveryNotes;
    private final SalesInvoiceService invoices;
    private final SalesReports reports;

    public SellingController(CompanyService company, SellingSettings settings, CustomerService customers,
                             SellingPrices prices, QuotationService quotations, SalesOrderService orders,
                             DeliveryNoteService deliveryNotes, SalesInvoiceService invoices, SalesReports reports) {
        this.company = company;
        this.settings = settings;
        this.customers = customers;
        this.prices = prices;
        this.quotations = quotations;
        this.orders = orders;
        this.deliveryNotes = deliveryNotes;
        this.invoices = invoices;
        this.reports = reports;
    }

    public record StatusBody(String status, String reason) {
    }

    public record ToOrderBody(LocalDate deliveryDate) {
    }

    public record FromOrdersBody(List<String> orders) {
    }

    public record FromDeliveryNotesBody(List<String> deliveryNotes, LocalDate postingDate) {
    }

    public record BillMonthBody(String month, LocalDate postingDate) {
    }

    public record SentBody(Boolean sent) {
    }

    public record Created(List<String> names) {
    }

    private static boolean owner(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_OWNER".equals(a.getAuthority()));
    }

    // ---------- azienda e impostazioni ----------

    @GetMapping("/company")
    public Company company() {
        return company.get();
    }

    @PutMapping("/company")
    @PreAuthorize(OWNER_ONLY)
    public Company saveCompany(@RequestBody Company body) {
        return company.save(body);
    }

    @GetMapping("/selling-settings")
    public SellingSettings.Values sellingSettings() {
        return settings.get();
    }

    @PutMapping("/selling-settings")
    @PreAuthorize(OWNER_ONLY)
    public SellingSettings.Values saveSellingSettings(@RequestBody SellingSettings.Values body) {
        return settings.save(body);
    }

    // ---------- clienti ----------

    /** I crediti verso i clienti li vede solo il titolare: per gli altri sono zero. */
    @GetMapping("/customers")
    public List<Customer.Summary> customers(@RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "false") boolean all, Authentication auth) {
        List<Customer.Summary> rows = customers.list(q, all);
        return owner(auth) ? rows : rows.stream().map(r -> new Customer.Summary(r.name(), r.customerName(), r.taxId(),
                r.city(), r.phone(), r.email(), r.disabled(), r.openOrders(), r.toBill(), 0, 0)).toList();
    }

    @GetMapping("/customers/{name}")
    public Customer customer(@PathVariable String name) {
        return customers.get(name);
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public Customer createCustomer(@RequestBody Customer.Form body) {
        return customers.create(body);
    }

    @PutMapping("/customers/{name}")
    public Customer updateCustomer(@PathVariable String name, @RequestBody Customer.Form body) {
        return customers.update(name, body);
    }

    @DeleteMapping("/customers/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCustomer(@PathVariable String name) {
        customers.delete(name);
    }

    /** Prezzo proposto: listino del cliente, listino di vendita, prezzo dell'articolo. Il costo solo al titolare. */
    @GetMapping("/selling-price")
    public SellingPrices.Quote sellingPrice(@RequestParam String item, @RequestParam(required = false) String customer,
                                            @RequestParam(required = false) String uom, Authentication auth) {
        Customer c = customer == null || customer.isBlank() ? null : customers.get(customer);
        SellingPrices.Quote q = prices.quote(item, c, uom);
        return owner(auth) ? q : new SellingPrices.Quote(q.rate(), q.uom(), q.conversionFactor(), q.discountPct(),
                q.source(), 0);
    }

    // ---------- offerte ----------

    @GetMapping("/quotations")
    public List<Quotation.Summary> quotations(@RequestParam(required = false) String status,
                                              @RequestParam(required = false) String customer,
                                              @RequestParam(defaultValue = "100") int limit) {
        return quotations.list(status, customer, limit);
    }

    @GetMapping("/quotations/{name}")
    public Quotation quotation(@PathVariable String name) {
        return quotations.get(name);
    }

    @PostMapping("/quotations")
    @ResponseStatus(HttpStatus.CREATED)
    public Quotation createQuotation(@RequestBody Quotation.Form body, @AuthenticationPrincipal Jwt user) {
        return quotations.create(body, user.getSubject());
    }

    @PutMapping("/quotations/{name}")
    public Quotation updateQuotation(@PathVariable String name, @RequestBody Quotation.Form body) {
        return quotations.update(name, body);
    }

    @DeleteMapping("/quotations/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQuotation(@PathVariable String name) {
        quotations.delete(name);
    }

    /** Draft, Open (inviata), Lost (rifiutata, con il motivo). */
    @PostMapping("/quotations/{name}/status")
    public Quotation quotationStatus(@PathVariable String name, @RequestBody StatusBody body) {
        return quotations.setStatus(name, body.status(), body.reason());
    }

    /** Il cliente accetta: l'offerta diventa un ordine in bozza. */
    @PostMapping("/quotations/{name}/sales-order")
    @ResponseStatus(HttpStatus.CREATED)
    public SalesOrder quotationToOrder(@PathVariable String name, @RequestBody(required = false) ToOrderBody body,
                                       @AuthenticationPrincipal Jwt user) {
        return orders.fromQuotation(name, body == null ? null : body.deliveryDate(), user.getSubject());
    }

    // ---------- ordini clienti ----------

    @GetMapping("/sales-orders")
    public List<SalesOrder.Summary> salesOrders(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) String customer,
                                                @RequestParam(required = false) String item,
                                                @RequestParam(defaultValue = "100") int limit) {
        return orders.list(status, customer, item, limit);
    }

    @GetMapping("/sales-orders/{name}")
    public SalesOrder salesOrder(@PathVariable String name) {
        return orders.get(name);
    }

    @PostMapping("/sales-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public SalesOrder createSalesOrder(@RequestBody SalesOrder.Form body,
                                       @RequestParam(defaultValue = "false") boolean submit,
                                       @AuthenticationPrincipal Jwt user) {
        SalesOrder o = orders.create(body, user.getSubject());
        return submit ? orders.submit(o.name(), user.getSubject()) : o;
    }

    @PutMapping("/sales-orders/{name}")
    public SalesOrder updateSalesOrder(@PathVariable String name, @RequestBody SalesOrder.Form body) {
        return orders.update(name, body);
    }

    @DeleteMapping("/sales-orders/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSalesOrder(@PathVariable String name) {
        orders.delete(name);
    }

    @PostMapping("/sales-orders/{name}/submit")
    public SalesOrder submitSalesOrder(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return orders.submit(name, user.getSubject());
    }

    @PostMapping("/sales-orders/{name}/close")
    public SalesOrder closeSalesOrder(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return orders.close(name, user.getSubject());
    }

    @PostMapping("/sales-orders/{name}/reopen")
    public SalesOrder reopenSalesOrder(@PathVariable String name) {
        return orders.reopen(name);
    }

    @PostMapping("/sales-orders/{name}/cancel")
    @PreAuthorize(OWNER_ONLY)
    public SalesOrder cancelSalesOrder(@PathVariable String name) {
        return orders.cancel(name);
    }

    /** DDT in bozza con quello che resta da consegnare dell'ordine. */
    @PostMapping("/sales-orders/{name}/delivery-note")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryNote orderToDeliveryNote(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return deliveryNotes.fromOrders(List.of(name), user.getSubject());
    }

    /** Fattura accompagnatoria in bozza di quello che resta da consegnare dell'ordine. */
    @PostMapping("/sales-orders/{name}/invoice")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public SalesInvoice orderToInvoice(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return invoices.fromSalesOrder(name, user.getSubject());
    }

    // ---------- DDT e resi ----------

    @GetMapping("/delivery-notes")
    public List<DeliveryNote.Summary> deliveryNotesList(@RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String customer,
                                                        @RequestParam(required = false) String month,
                                                        @RequestParam(defaultValue = "100") int limit) {
        return deliveryNotes.list(status, customer, month, limit);
    }

    @GetMapping("/delivery-notes/{name}")
    public DeliveryNote deliveryNote(@PathVariable String name) {
        return deliveryNotes.get(name);
    }

    @PostMapping("/delivery-notes")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryNote createDeliveryNote(@RequestBody DeliveryNote.Form body,
                                           @RequestParam(defaultValue = "false") boolean submit,
                                           @AuthenticationPrincipal Jwt user) {
        DeliveryNote d = deliveryNotes.create(body, user.getSubject());
        return submit ? deliveryNotes.submit(d.name(), user.getSubject()) : d;
    }

    @PostMapping("/delivery-notes/from-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryNote deliveryNoteFromOrders(@RequestBody FromOrdersBody body, @AuthenticationPrincipal Jwt user) {
        return deliveryNotes.fromOrders(body.orders(), user.getSubject());
    }

    @PutMapping("/delivery-notes/{name}")
    public DeliveryNote updateDeliveryNote(@PathVariable String name, @RequestBody DeliveryNote.Form body,
                                           @RequestParam(defaultValue = "false") boolean submit,
                                           @AuthenticationPrincipal Jwt user) {
        DeliveryNote d = deliveryNotes.update(name, body);
        return submit ? deliveryNotes.submit(d.name(), user.getSubject()) : d;
    }

    @DeleteMapping("/delivery-notes/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDeliveryNote(@PathVariable String name) {
        deliveryNotes.delete(name);
    }

    /** Emissione: numero, scarico del magazzino. Il DDT torna con il nome definitivo. */
    @PostMapping("/delivery-notes/{name}/submit")
    public DeliveryNote submitDeliveryNote(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return deliveryNotes.submit(name, user.getSubject());
    }

    @PostMapping("/delivery-notes/{name}/reopen")
    @PreAuthorize(OWNER_ONLY)
    public DeliveryNote reopenDeliveryNote(@PathVariable String name) {
        return deliveryNotes.reopen(name);
    }

    @PostMapping("/delivery-notes/{name}/cancel")
    @PreAuthorize(OWNER_ONLY)
    public DeliveryNote cancelDeliveryNote(@PathVariable String name) {
        return deliveryNotes.cancel(name);
    }

    /** Reso del cliente in bozza: la merce del DDT che si può ancora rendere. */
    @PostMapping("/delivery-notes/{name}/return")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryNote deliveryNoteReturn(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return deliveryNotes.makeReturn(name, user.getSubject());
    }

    // ---------- fatture e incassi (titolare) ----------

    @GetMapping("/sales-invoices")
    @PreAuthorize(OWNER_ONLY)
    public List<SalesInvoice.Summary> salesInvoices(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String type,
                                                    @RequestParam(required = false) String customer,
                                                    @RequestParam(defaultValue = "100") int limit) {
        return invoices.list(status, type, customer, limit);
    }

    @GetMapping("/sales-invoices/{name}")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice salesInvoice(@PathVariable String name) {
        return invoices.get(name);
    }

    @PostMapping("/sales-invoices")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public SalesInvoice createSalesInvoice(@RequestBody SalesInvoice.Form body, @AuthenticationPrincipal Jwt user) {
        return invoices.create(body, user.getSubject());
    }

    @PutMapping("/sales-invoices/{name}")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice updateSalesInvoice(@PathVariable String name, @RequestBody SalesInvoice.Form body) {
        return invoices.update(name, body);
    }

    @DeleteMapping("/sales-invoices/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSalesInvoice(@PathVariable String name) {
        invoices.delete(name);
    }

    @PostMapping("/sales-invoices/from-delivery-notes")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public SalesInvoice invoiceFromDeliveryNotes(@RequestBody FromDeliveryNotesBody body,
                                                 @AuthenticationPrincipal Jwt user) {
        return invoices.fromDeliveryNotes(body.deliveryNotes(), body.postingDate(), user.getSubject());
    }

    /** Fatturazione differita del mese: una bozza TD24 per cliente. */
    @PostMapping("/sales-invoices/bill-month")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public Created billMonth(@RequestBody BillMonthBody body, @AuthenticationPrincipal Jwt user) {
        return new Created(invoices.billMonth(body.month(), body.postingDate(), user.getSubject()));
    }

    @PostMapping("/sales-invoices/{name}/submit")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice submitSalesInvoice(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return invoices.submit(name, user.getSubject());
    }

    @PostMapping("/sales-invoices/{name}/reopen")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice reopenSalesInvoice(@PathVariable String name) {
        return invoices.reopen(name);
    }

    @PostMapping("/sales-invoices/{name}/cancel")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice cancelSalesInvoice(@PathVariable String name) {
        return invoices.cancel(name);
    }

    @PostMapping("/sales-invoices/{name}/credit-note")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public SalesInvoice creditNote(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return invoices.creditNote(name, user.getSubject());
    }

    @PostMapping("/sales-invoices/{name}/sent")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice markSent(@PathVariable String name, @RequestBody(required = false) SentBody body) {
        return invoices.markSent(name, body == null || body.sent() == null || body.sent());
    }

    /** Il file XML FatturaPA da caricare sul portale dell'Agenzia o da dare all'intermediario. */
    @GetMapping("/sales-invoices/{name}/xml")
    @PreAuthorize(OWNER_ONLY)
    public ResponseEntity<byte[]> invoiceXml(@PathVariable String name) {
        SalesInvoiceService.XmlFile file = invoices.xml(name);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.content().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/sales-invoices/{name}/payments")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public SalesInvoice addPayment(@PathVariable String name, @RequestBody SalesInvoice.PaymentForm body,
                                   @AuthenticationPrincipal Jwt user) {
        return invoices.addPayment(name, body, user.getSubject());
    }

    @DeleteMapping("/customer-payments/{name}")
    @PreAuthorize(OWNER_ONLY)
    public SalesInvoice deletePayment(@PathVariable String name) {
        return invoices.deletePayment(name);
    }

    // ---------- report ----------

    /** I numeri delle vendite. Crediti e venduto solo al titolare. */
    @GetMapping("/selling/overview")
    public SalesReports.Overview overview(Authentication auth) {
        SalesReports.Overview o = reports.overview();
        return owner(auth) ? o : new SalesReports.Overview(o.ordersToDeliver(), o.lateOrders(), o.deliveryNotesToBill(),
                0, 0, 0, 0, 0, 0);
    }

    @GetMapping("/selling/to-deliver")
    public List<SalesReports.ToDeliver> toDeliver() {
        return reports.toDeliver();
    }

    @GetMapping("/selling/receivables")
    @PreAuthorize(OWNER_ONLY)
    public List<SalesReports.Receivable> receivables(@RequestParam(required = false) String customer) {
        return reports.receivables(customer);
    }

    @GetMapping("/selling/aging")
    @PreAuthorize(OWNER_ONLY)
    public List<SalesReports.Aging> aging() {
        return reports.aging();
    }

    @GetMapping("/selling/analysis")
    @PreAuthorize(OWNER_ONLY)
    public List<SalesReports.Sales> analysis(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "customer") String by) {
        return reports.sales(from, to, by);
    }
}
