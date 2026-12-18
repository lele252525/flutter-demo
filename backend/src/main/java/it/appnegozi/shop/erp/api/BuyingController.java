package it.appnegozi.shop.erp.api;

import it.appnegozi.shop.erp.buying.BuyingReports;
import it.appnegozi.shop.erp.buying.BuyingSettings;
import it.appnegozi.shop.erp.buying.ItemSupplierService;
import it.appnegozi.shop.erp.buying.PurchaseInvoice;
import it.appnegozi.shop.erp.buying.PurchaseInvoiceService;
import it.appnegozi.shop.erp.buying.PurchaseOrder;
import it.appnegozi.shop.erp.buying.PurchaseOrderService;
import it.appnegozi.shop.erp.buying.PurchaseReceipt;
import it.appnegozi.shop.erp.buying.PurchaseReceiptService;
import it.appnegozi.shop.erp.buying.Supplier;
import it.appnegozi.shop.erp.buying.SupplierService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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

import java.time.LocalDate;
import java.util.List;

/**
 * API degli acquisti: fornitori e loro articoli, ordini, ricevimenti merce e resi, fatture dei
 * fornitori con i pagamenti, scadenzario, analisi e proposte d'ordine. Fatture, pagamenti e
 * annullamenti sono del titolare.
 */
@RestController
@RequestMapping("/api/manage/erp")
public class BuyingController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final SupplierService suppliers;
    private final ItemSupplierService itemSuppliers;
    private final PurchaseOrderService orders;
    private final PurchaseReceiptService receipts;
    private final PurchaseInvoiceService invoices;
    private final BuyingReports reports;
    private final BuyingSettings settings;

    public BuyingController(SupplierService suppliers, ItemSupplierService itemSuppliers, PurchaseOrderService orders,
                            PurchaseReceiptService receipts, PurchaseInvoiceService invoices, BuyingReports reports,
                            BuyingSettings settings) {
        this.suppliers = suppliers;
        this.itemSuppliers = itemSuppliers;
        this.orders = orders;
        this.receipts = receipts;
        this.invoices = invoices;
        this.reports = reports;
        this.settings = settings;
    }

    // ---------- impostazioni ----------

    @GetMapping("/buying-settings")
    public BuyingSettings.Values buyingSettings() {
        return settings.get();
    }

    @PutMapping("/buying-settings")
    @PreAuthorize(OWNER_ONLY)
    public BuyingSettings.Values saveBuyingSettings(@RequestBody BuyingSettings.Values body) {
        return settings.save(body);
    }

    // ---------- fornitori ----------

    /** Il debito verso i fornitori lo vede solo il titolare: per gli altri è zero. */
    @GetMapping("/suppliers")
    public List<Supplier.Summary> suppliers(@RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "false") boolean all,
                                            org.springframework.security.core.Authentication auth) {
        List<Supplier.Summary> rows = suppliers.list(q, all);
        boolean owner = auth.getAuthorities().stream().anyMatch(a -> "ROLE_OWNER".equals(a.getAuthority()));
        return owner ? rows : rows.stream().map(r -> new Supplier.Summary(r.name(), r.supplierName(), r.taxId(),
                r.city(), r.phone(), r.email(), r.disabled(), r.openOrders(), 0, 0)).toList();
    }

    @GetMapping("/suppliers/{name}")
    public Supplier supplier(@PathVariable String name) {
        return suppliers.get(name);
    }

    @PostMapping("/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    public Supplier createSupplier(@RequestBody Supplier.Form body) {
        return suppliers.create(body);
    }

    @PutMapping("/suppliers/{name}")
    public Supplier updateSupplier(@PathVariable String name, @RequestBody Supplier.Form body) {
        return suppliers.update(name, body);
    }

    @DeleteMapping("/suppliers/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSupplier(@PathVariable String name) {
        suppliers.delete(name);
    }

    @GetMapping("/suppliers/{name}/items")
    public List<ItemSupplierService.ItemSupplier> supplierItems(@PathVariable String name) {
        return itemSuppliers.forSupplier(name);
    }

    // ---------- articoli dei fornitori ----------

    @GetMapping("/items/{code}/suppliers")
    public List<ItemSupplierService.ItemSupplier> itemSuppliers(@PathVariable String code) {
        return itemSuppliers.forItem(code);
    }

    @PutMapping("/item-suppliers")
    public ItemSupplierService.ItemSupplier saveItemSupplier(@RequestBody ItemSupplierService.Form body) {
        return itemSuppliers.save(body);
    }

    @DeleteMapping("/items/{code}/suppliers/{supplier}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItemSupplier(@PathVariable String code, @PathVariable String supplier) {
        itemSuppliers.delete(code, supplier);
    }

    @GetMapping("/items/{code}/purchase-quote")
    public ItemSupplierService.Quote quote(@PathVariable String code, @RequestParam(required = false) String supplier,
                                           @RequestParam(required = false) String uom) {
        return itemSuppliers.quote(code, supplier, uom);
    }

    @GetMapping("/items/{code}/purchase-prices")
    public List<BuyingReports.PricePoint> priceHistory(@PathVariable String code,
                                                       @RequestParam(defaultValue = "20") int limit) {
        return reports.priceHistory(code, limit);
    }

    // ---------- ordini ai fornitori ----------

    @GetMapping("/purchase-orders")
    public List<PurchaseOrder.Summary> purchaseOrders(@RequestParam(required = false) String status,
                                                      @RequestParam(required = false) String supplier,
                                                      @RequestParam(required = false) String item,
                                                      @RequestParam(defaultValue = "100") int limit) {
        return orders.list(status, supplier, item, limit);
    }

    @GetMapping("/purchase-orders/{name}")
    public PurchaseOrder purchaseOrder(@PathVariable String name) {
        return orders.get(name);
    }

    @PostMapping("/purchase-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseOrder createPurchaseOrder(@RequestBody PurchaseOrder.Form body,
                                             @RequestParam(defaultValue = "false") boolean submit,
                                             @AuthenticationPrincipal Jwt user) {
        PurchaseOrder o = orders.create(body, user.getSubject());
        return submit ? orders.submit(o.name(), user.getSubject()) : o;
    }

    @PutMapping("/purchase-orders/{name}")
    public PurchaseOrder updatePurchaseOrder(@PathVariable String name, @RequestBody PurchaseOrder.Form body) {
        return orders.update(name, body);
    }

    @DeleteMapping("/purchase-orders/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePurchaseOrder(@PathVariable String name) {
        orders.delete(name);
    }

    @PostMapping("/purchase-orders/{name}/submit")
    public PurchaseOrder submitPurchaseOrder(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return orders.submit(name, user.getSubject());
    }

    @PostMapping("/purchase-orders/{name}/close")
    public PurchaseOrder closePurchaseOrder(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return orders.close(name, user.getSubject());
    }

    @PostMapping("/purchase-orders/{name}/reopen")
    public PurchaseOrder reopenPurchaseOrder(@PathVariable String name) {
        return orders.reopen(name);
    }

    @PostMapping("/purchase-orders/{name}/cancel")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseOrder cancelPurchaseOrder(@PathVariable String name) {
        return orders.cancel(name);
    }

    /** Modulo di ricevimento già compilato con quello che resta da ricevere. */
    @GetMapping("/purchase-orders/{name}/receipt-form")
    public PurchaseReceipt.Form receiptForm(@PathVariable String name) {
        return receipts.fromOrders(List.of(name));
    }

    @GetMapping("/purchase-orders/{name}/invoice-form")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice.Form orderInvoiceForm(@PathVariable String name) {
        return invoices.fromOrder(name);
    }

    // ---------- ricevimenti merce ----------

    @GetMapping("/purchase-receipts")
    public List<PurchaseReceipt.Summary> purchaseReceipts(@RequestParam(required = false) String status,
                                                          @RequestParam(required = false) String supplier,
                                                          @RequestParam(name = "purchase_order", required = false) String order,
                                                          @RequestParam(name = "is_return", required = false) Boolean returns,
                                                          @RequestParam(defaultValue = "100") int limit) {
        return receipts.list(status, supplier, order, returns, limit);
    }

    @GetMapping("/purchase-receipts/{name}")
    public PurchaseReceipt purchaseReceipt(@PathVariable String name) {
        return receipts.get(name);
    }

    /** Nuovo ricevimento; con {@code submit=true} la merce entra subito in magazzino. */
    @PostMapping("/purchase-receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseReceipt createPurchaseReceipt(@RequestBody PurchaseReceipt.Form body,
                                                 @RequestParam(defaultValue = "false") boolean submit,
                                                 @AuthenticationPrincipal Jwt user) {
        return receipts.create(body, user.getSubject(), submit);
    }

    @PutMapping("/purchase-receipts/{name}")
    public PurchaseReceipt updatePurchaseReceipt(@PathVariable String name, @RequestBody PurchaseReceipt.Form body) {
        return receipts.update(name, body);
    }

    @DeleteMapping("/purchase-receipts/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePurchaseReceipt(@PathVariable String name) {
        receipts.delete(name);
    }

    @PostMapping("/purchase-receipts/{name}/submit")
    public PurchaseReceipt submitPurchaseReceipt(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return receipts.submit(name, user.getSubject());
    }

    @PostMapping("/purchase-receipts/{name}/cancel")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseReceipt cancelPurchaseReceipt(@PathVariable String name) {
        return receipts.cancel(name);
    }

    @PostMapping("/purchase-receipts/{name}/return")
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseReceipt returnToSupplier(@PathVariable String name, @RequestBody PurchaseReceipt.ReturnForm body,
                                            @AuthenticationPrincipal Jwt user) {
        return receipts.createReturn(name, body, user.getSubject());
    }

    @GetMapping("/purchase-receipts/{name}/invoice-form")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice.Form receiptInvoiceForm(@PathVariable String name) {
        return invoices.fromReceipts(List.of(name));
    }

    // ---------- fatture dei fornitori e pagamenti (titolare) ----------

    @GetMapping("/purchase-invoices")
    @PreAuthorize(OWNER_ONLY)
    public List<PurchaseInvoice.Summary> purchaseInvoices(
            @RequestParam(required = false) String state, @RequestParam(required = false) String supplier,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "100") int limit) {
        return invoices.list(state, supplier, from, to, limit);
    }

    @GetMapping("/purchase-invoices/{name}")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice purchaseInvoice(@PathVariable String name) {
        return invoices.get(name);
    }

    @PostMapping("/purchase-invoices")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseInvoice createPurchaseInvoice(@RequestBody PurchaseInvoice.Form body,
                                                 @RequestParam(defaultValue = "false") boolean submit,
                                                 @AuthenticationPrincipal Jwt user) {
        PurchaseInvoice p = invoices.create(body, user.getSubject());
        return submit ? invoices.submit(p.name(), user.getSubject()) : p;
    }

    @PutMapping("/purchase-invoices/{name}")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice updatePurchaseInvoice(@PathVariable String name, @RequestBody PurchaseInvoice.Form body) {
        return invoices.update(name, body);
    }

    @DeleteMapping("/purchase-invoices/{name}")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePurchaseInvoice(@PathVariable String name) {
        invoices.delete(name);
    }

    @PostMapping("/purchase-invoices/{name}/submit")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice submitPurchaseInvoice(@PathVariable String name, @AuthenticationPrincipal Jwt user) {
        return invoices.submit(name, user.getSubject());
    }

    @PostMapping("/purchase-invoices/{name}/cancel")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice cancelPurchaseInvoice(@PathVariable String name) {
        return invoices.cancel(name);
    }

    @PostMapping("/purchase-invoices/{name}/payments")
    @PreAuthorize(OWNER_ONLY)
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseInvoice pay(@PathVariable String name, @RequestBody PurchaseInvoice.PaymentForm body,
                               @AuthenticationPrincipal Jwt user) {
        return invoices.addPayment(name, body, user.getSubject());
    }

    @DeleteMapping("/supplier-payments/{name}")
    @PreAuthorize(OWNER_ONLY)
    public PurchaseInvoice deletePayment(@PathVariable String name) {
        return invoices.deletePayment(name);
    }

    // ---------- report e proposte ----------

    @GetMapping("/reports/payables")
    @PreAuthorize(OWNER_ONLY)
    public BuyingReports.Payables payables(@RequestParam(required = false) String supplier) {
        return reports.payables(supplier);
    }

    @GetMapping("/reports/to-receive")
    public List<BuyingReports.Pending> toReceive(@RequestParam(required = false) String supplier,
                                                 @RequestParam(required = false) String item,
                                                 @RequestParam(defaultValue = "false") boolean late) {
        return reports.pending(supplier, item, late);
    }

    @GetMapping("/reports/to-bill")
    @PreAuthorize(OWNER_ONLY)
    public List<BuyingReports.ToBill> toBill(@RequestParam(required = false) String supplier) {
        return reports.toBill(supplier);
    }

    @GetMapping("/reports/purchases-by-supplier")
    @PreAuthorize(OWNER_ONLY)
    public List<BuyingReports.BySupplier> bySupplier(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.bySupplier(from, to);
    }

    @GetMapping("/reports/purchases-by-item")
    @PreAuthorize(OWNER_ONLY)
    public List<BuyingReports.ByItem> byItem(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String supplier) {
        return reports.byItem(from, to, supplier);
    }

    @GetMapping("/purchase-proposals")
    public List<BuyingReports.Proposal> proposals(@RequestParam(name = "item_group", required = false) String group,
                                                  @RequestParam(required = false) String warehouse) {
        return reports.reorderProposals(group, warehouse);
    }

    public record ProposalNeeds(List<BuyingReports.Need> needs, String warehouse) {
    }

    @PostMapping("/purchase-proposals")
    public List<BuyingReports.Proposal> proposalsFor(@RequestBody ProposalNeeds body) {
        return reports.proposalsFor(body.needs() == null ? List.of() : body.needs(), body.warehouse());
    }

    public record CreateOrders(List<BuyingReports.Choice> items) {
    }

    public record Created(List<String> purchaseOrders) {
    }

    @PostMapping("/purchase-proposals/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public Created createOrders(@RequestBody CreateOrders body, @AuthenticationPrincipal Jwt user) {
        return new Created(reports.createOrders(body.items() == null ? List.of() : body.items(), user.getSubject()));
    }
}
