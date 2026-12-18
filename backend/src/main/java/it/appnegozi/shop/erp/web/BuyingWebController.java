package it.appnegozi.shop.erp.web;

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
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pagine degli acquisti: fornitori, ordini ai fornitori, ricevimenti merce e resi, fatture
 * dei fornitori con i pagamenti, scadenzario, proposte d'ordine e analisi. Fatture,
 * scadenzario e analisi sono del titolare.
 */
@Controller
@RequestMapping("/gestionale")
public class BuyingWebController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final SupplierService suppliers;
    private final ItemSupplierService itemSuppliers;
    private final PurchaseOrderService orders;
    private final PurchaseReceiptService receipts;
    private final PurchaseInvoiceService invoices;
    private final BuyingReports reports;
    private final BuyingSettings settings;
    private final ItemRepository items;
    private final Lookups lookups;
    private final Clock clock;

    public BuyingWebController(SupplierService suppliers, ItemSupplierService itemSuppliers,
                               PurchaseOrderService orders, PurchaseReceiptService receipts,
                               PurchaseInvoiceService invoices, BuyingReports reports, BuyingSettings settings,
                               ItemRepository items, Lookups lookups, Clock clock) {
        this.suppliers = suppliers;
        this.itemSuppliers = itemSuppliers;
        this.orders = orders;
        this.receipts = receipts;
        this.invoices = invoices;
        this.reports = reports;
        this.settings = settings;
        this.items = items;
        this.lookups = lookups;
        this.clock = clock;
    }

    // =====================================================================
    // Fornitori
    // =====================================================================

    @GetMapping("/fornitori")
    public String supplierList(@RequestParam(required = false) String q,
                               @RequestParam(defaultValue = "false") boolean tutti, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("tutti", tutti);
        model.addAttribute("rows", suppliers.list(blank(q), tutti));
        return "gestionale/acquisti/fornitori";
    }

    @GetMapping("/fornitori/nuovo")
    public String newSupplier(Model model) {
        model.addAttribute("form", new Supplier.Form(null, null, false, "IT", null, null, null, null, null, null,
                null, null, null, null, null, 0, false, 0, null, false));
        return "gestionale/acquisti/fornitore-modulo";
    }

    @PostMapping("/fornitori/nuovo")
    public String createSupplier(@ModelAttribute("form") Supplier.Form form, Model model, RedirectAttributes flash) {
        try {
            Supplier s = suppliers.create(form);
            flash.addFlashAttribute("ok", "Fornitore " + s.supplierName() + " salvato");
            return "redirect:/gestionale/fornitori/" + s.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            return "gestionale/acquisti/fornitore-modulo";
        }
    }

    @GetMapping("/fornitori/{name}")
    public String supplier(@PathVariable String name, Model model) {
        Supplier s = suppliers.get(name);
        model.addAttribute("s", s);
        model.addAttribute("itemRows", itemSuppliers.forSupplier(name));
        model.addAttribute("openOrders", orders.list("open", name, null, 50));
        model.addAttribute("recentOrders", orders.list(null, name, null, 10));
        model.addAttribute("receiptRows", receipts.list(null, name, null, null, 10));
        model.addAttribute("pending", reports.pending(name, null, false));
        if (WebModelAdvice.current().isOwner()) {
            model.addAttribute("invoiceRows", invoices.list(null, name, null, null, 20));
            model.addAttribute("payables", reports.payables(name));
        }
        lookups.forDocuments(model);
        return "gestionale/acquisti/fornitore";
    }

    @GetMapping("/fornitori/{name}/modifica")
    public String editSupplier(@PathVariable String name, Model model) {
        Supplier s = suppliers.get(name);
        model.addAttribute("s", s);
        model.addAttribute("form", new Supplier.Form(s.name(), s.supplierName(), s.individual(), s.country(),
                s.taxId(), s.fiscalCode(), s.addressLine(), s.pincode(), s.city(), s.province(), s.email(), s.phone(),
                s.pec(), s.iban(), s.contactPerson(), s.paymentDays(), s.paymentEndOfMonth(), s.leadTimeDays(),
                s.notes(), s.disabled()));
        return "gestionale/acquisti/fornitore-modulo";
    }

    @PostMapping("/fornitori/{name}/modifica")
    public String updateSupplier(@PathVariable String name, @ModelAttribute("form") Supplier.Form form, Model model,
                                 RedirectAttributes flash) {
        Supplier s = suppliers.get(name);
        try {
            suppliers.update(name, form);
            flash.addFlashAttribute("ok", "Modifiche salvate");
            return "redirect:/gestionale/fornitori/" + name;
        } catch (ValidationError e) {
            model.addAttribute("s", s);
            model.addAttribute("error", e.getMessage());
            return "gestionale/acquisti/fornitore-modulo";
        }
    }

    @PostMapping("/fornitori/{name}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deleteSupplier(@PathVariable String name, RedirectAttributes flash) {
        try {
            suppliers.delete(name);
            flash.addFlashAttribute("ok", "Fornitore " + name + " eliminato");
            return "redirect:/gestionale/fornitori";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fornitori/" + name;
        }
    }

    /** Articolo del fornitore (dalla scheda del fornitore o da quella dell'articolo). */
    @PostMapping({"/fornitori/{name}/articoli", "/articoli/{code}/fornitori"})
    public String saveItemSupplier(@PathVariable(required = false) String name,
                                   @PathVariable(required = false) String code,
                                   @RequestParam(required = false) String articolo,
                                   @RequestParam(required = false) String fornitore,
                                   @RequestParam(required = false) String codiceFornitore,
                                   @RequestParam(required = false) String unita,
                                   @RequestParam(required = false) Double prezzo,
                                   @RequestParam(required = false) Double minimo,
                                   @RequestParam(required = false) Integer giorni,
                                   @RequestParam(defaultValue = "false") boolean abituale,
                                   RedirectAttributes flash) {
        String item = code != null ? code : blank(articolo);
        String sup = name != null ? name : blank(fornitore);
        String back = code != null ? "redirect:/gestionale/articoli/" + code + "#fornitori"
                : "redirect:/gestionale/fornitori/" + name + "#articoli";
        try {
            if (item == null || sup == null) {
                throw new ValidationError(code != null ? "Scegli il fornitore" : "Scrivi il codice dell'articolo");
            }
            itemSuppliers.save(new ItemSupplierService.Form(item, sup, blank(codiceFornitore), blank(unita), prezzo,
                    minimo, giorni, abituale ? Boolean.TRUE : null));
            flash.addFlashAttribute("ok", "Condizioni d'acquisto di " + item + " salvate");
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return back;
    }

    @PostMapping("/fornitori/{name}/articoli/{code}/elimina")
    public String deleteItemSupplier(@PathVariable String name, @PathVariable String code,
                                     @RequestParam(defaultValue = "fornitore") String da, RedirectAttributes flash) {
        itemSuppliers.delete(code, name);
        flash.addFlashAttribute("ok", "Articolo " + code + " tolto dal fornitore");
        return "articolo".equals(da) ? "redirect:/gestionale/articoli/" + code + "#fornitori"
                : "redirect:/gestionale/fornitori/" + name + "#articoli";
    }

    // =====================================================================
    // Ordini ai fornitori
    // =====================================================================

    /** {@code vista}: ordini, oppure righe (merce in arrivo, riga per riga). */
    @GetMapping("/ordini-fornitori")
    public String orderList(@RequestParam(required = false) String stato, @RequestParam(required = false) String fornitore,
                            @RequestParam(required = false) String articolo,
                            @RequestParam(defaultValue = "ordini") String vista, Model model) {
        model.addAttribute("stato", stato);
        model.addAttribute("fornitore", fornitore);
        model.addAttribute("articolo", articolo);
        model.addAttribute("vista", vista);
        model.addAttribute("supplierOptions", suppliers.list(null, true));
        if ("righe".equals(vista)) {
            model.addAttribute("pending", reports.pending(blank(fornitore), blank(articolo), "late".equals(stato)));
        } else {
            model.addAttribute("rows", orders.list(blank(stato), blank(fornitore), blank(articolo), 200));
        }
        return "gestionale/acquisti/ordini";
    }

    @GetMapping("/ordini-fornitori/nuovo")
    public String newOrder(@RequestParam(required = false) String fornitore, Model model) {
        BuyingWebForm form = new BuyingWebForm();
        form.setSupplier(fornitore);
        form.setDate(LocalDate.now(clock));
        model.addAttribute("form", form.withBlankRows(5));
        return orderForm(model, null);
    }

    @PostMapping("/ordini-fornitori/nuovo")
    public String createOrder(@ModelAttribute("form") BuyingWebForm form, @RequestParam(defaultValue = "bozza") String azione,
                              Model model, RedirectAttributes flash) {
        try {
            PurchaseOrder o = orders.create(form.toOrder(items), user());
            if ("conferma".equals(azione)) {
                orders.submit(o.name(), user());
                flash.addFlashAttribute("ok", "Ordine confermato: la merce risulta in arrivo");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata: confermala quando l'ordine parte");
            }
            return "redirect:/gestionale/ordini-fornitori/" + o.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return orderForm(model, null);
        }
    }

    @GetMapping("/ordini-fornitori/{name}")
    public String order(@PathVariable String name, Model model) {
        PurchaseOrder o = orders.get(name);
        model.addAttribute("o", o);
        model.addAttribute("s", suppliers.get(o.supplier()));
        model.addAttribute("today", LocalDate.now(clock));
        model.addAttribute("receiptRows", receipts.list(null, null, name, null, 50));
        if (WebModelAdvice.current().isOwner()) {
            model.addAttribute("invoiceRows", invoices.list(null, o.supplier(), null, null, 200).stream()
                    .filter(i -> invoiceTouchesOrder(i.name(), name)).toList());
        }
        return "gestionale/acquisti/ordine";
    }

    private boolean invoiceTouchesOrder(String invoice, String order) {
        return invoices.get(invoice).items().stream().anyMatch(i -> order.equals(i.purchaseOrder()));
    }

    @GetMapping("/ordini-fornitori/{name}/modifica")
    public String editOrder(@PathVariable String name, Model model) {
        PurchaseOrder o = orders.get(name);
        model.addAttribute("form", BuyingWebForm.of(o).withBlankRows(3));
        return orderForm(model, o);
    }

    @PostMapping("/ordini-fornitori/{name}/modifica")
    public String updateOrder(@PathVariable String name, @ModelAttribute("form") BuyingWebForm form,
                              @RequestParam(defaultValue = "bozza") String azione, Model model, RedirectAttributes flash) {
        PurchaseOrder o = orders.get(name);
        try {
            orders.update(name, form.toOrder(items));
            if ("conferma".equals(azione)) {
                orders.submit(name, user());
                flash.addFlashAttribute("ok", "Ordine confermato: la merce risulta in arrivo");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/ordini-fornitori/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return orderForm(model, o);
        }
    }

    private String orderForm(Model model, PurchaseOrder o) {
        model.addAttribute("o", o);
        model.addAttribute("supplierOptions", suppliers.list(null, false));
        model.addAttribute("defaultVat", settings.get().defaultVatRate());
        lookups.forDocuments(model);
        return "gestionale/acquisti/ordine-modulo";
    }

    @PostMapping("/ordini-fornitori/{name}/conferma")
    public String submitOrder(@PathVariable String name, RedirectAttributes flash) {
        return orderAction(name, flash, () -> orders.submit(name, user()), "Ordine confermato: la merce risulta in arrivo");
    }

    @PostMapping("/ordini-fornitori/{name}/chiudi")
    public String closeOrder(@PathVariable String name, RedirectAttributes flash) {
        return orderAction(name, flash, () -> orders.close(name, user()),
                "Ordine chiuso: quello che manca non è più atteso");
    }

    @PostMapping("/ordini-fornitori/{name}/riapri")
    public String reopenOrder(@PathVariable String name, RedirectAttributes flash) {
        return orderAction(name, flash, () -> orders.reopen(name), "Ordine riaperto");
    }

    @PostMapping("/ordini-fornitori/{name}/annulla")
    @PreAuthorize(OWNER_ONLY)
    public String cancelOrder(@PathVariable String name, RedirectAttributes flash) {
        return orderAction(name, flash, () -> orders.cancel(name), "Ordine annullato");
    }

    @PostMapping("/ordini-fornitori/{name}/elimina")
    public String deleteOrder(@PathVariable String name, RedirectAttributes flash) {
        try {
            orders.delete(name);
            flash.addFlashAttribute("ok", "Ordine " + name + " eliminato");
            return "redirect:/gestionale/ordini-fornitori";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ordini-fornitori/" + name;
        }
    }

    private String orderAction(String name, RedirectAttributes flash, java.util.function.Supplier<?> action,
                               String message) {
        return action("/gestionale/ordini-fornitori/" + name, flash, action, message);
    }

    // =====================================================================
    // Ricevimenti merce e resi
    // =====================================================================

    @GetMapping("/ricevimenti")
    public String receiptList(@RequestParam(required = false) String stato, @RequestParam(required = false) String fornitore,
                              @RequestParam(required = false) String tipo, Model model) {
        model.addAttribute("stato", stato);
        model.addAttribute("fornitore", fornitore);
        model.addAttribute("tipo", tipo);
        model.addAttribute("supplierOptions", suppliers.list(null, true));
        Boolean returns = "resi".equals(tipo) ? Boolean.TRUE : "ricevimenti".equals(tipo) ? Boolean.FALSE : null;
        model.addAttribute("rows", receipts.list(blank(stato), blank(fornitore), null, returns, 200));
        model.addAttribute("openOrders", orders.list("open", null, null, 100));
        return "gestionale/acquisti/ricevimenti";
    }

    /** Nuovo ricevimento, già compilato con quello che manca degli ordini scelti. */
    @GetMapping("/ricevimenti/nuovo")
    public String newReceipt(@RequestParam(name = "ordine", required = false) List<String> ordini,
                             @RequestParam(required = false) String fornitore, Model model, RedirectAttributes flash) {
        BuyingWebForm form;
        if (ordini != null && !ordini.isEmpty()) {
            try {
                PurchaseReceipt.Form f = receipts.fromOrders(ordini);
                form = BuyingWebForm.of(f, orderLineInfo(ordini));
            } catch (ValidationError e) {
                flash.addFlashAttribute("error", e.getMessage());
                return "redirect:/gestionale/ricevimenti";
            }
        } else {
            form = new BuyingWebForm();
            form.setSupplier(fornitore);
        }
        if (form.getDate() == null) form.setDate(LocalDate.now(clock));
        model.addAttribute("form", form.withBlankRows(ordini == null || ordini.isEmpty() ? 5 : 1));
        model.addAttribute("ordini", ordini);
        return receiptForm(model, null);
    }

    /** Per le righe che vengono da un ordine: "PUR-ORD-2026-00001 · ordinati 2 Conf, ricevuti 1". */
    private java.util.function.Function<UUID, String> orderLineInfo(List<String> orderNames) {
        Map<UUID, String> info = new HashMap<>();
        for (String n : orderNames) {
            PurchaseOrder o = orders.get(n);
            for (PurchaseOrder.Item i : o.items()) {
                info.put(i.name(), o.name() + " · ordinati " + num(i.qty()) + " " + i.uom()
                        + (i.receivedQty() > 0 ? ", ricevuti " + num(i.receivedQty()) : ""));
            }
        }
        return id -> info.get(id);
    }

    @PostMapping("/ricevimenti/nuovo")
    public String createReceipt(@ModelAttribute("form") BuyingWebForm form,
                                @RequestParam(defaultValue = "conferma") String azione, Model model,
                                RedirectAttributes flash) {
        try {
            boolean submit = "conferma".equals(azione);
            PurchaseReceipt p = receipts.create(form.toReceipt(items), user(), submit);
            flash.addFlashAttribute("ok", submit ? "Merce ricevuta: il magazzino è aggiornato"
                    : "Bozza salvata: confermala quando la merce è controllata");
            return "redirect:/gestionale/ricevimenti/" + p.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(1);
            return receiptForm(model, null);
        }
    }

    @GetMapping("/ricevimenti/{name}")
    public String receipt(@PathVariable String name, Model model) {
        PurchaseReceipt p = receipts.get(name);
        model.addAttribute("p", p);
        model.addAttribute("returns", p.isReturn() ? List.of()
                : receipts.list(null, null, null, true, 200).stream()
                .filter(r -> name.equals(r.returnAgainst())).toList());
        if (WebModelAdvice.current().isOwner()) {
            model.addAttribute("invoiceRows", invoices.list(null, p.supplier(), null, null, 200).stream()
                    .filter(i -> invoices.get(i.name()).items().stream()
                            .anyMatch(r -> name.equals(r.purchaseReceipt())))
                    .toList());
        }
        return "gestionale/acquisti/ricevimento";
    }

    @GetMapping("/ricevimenti/{name}/modifica")
    public String editReceipt(@PathVariable String name, Model model) {
        PurchaseReceipt p = receipts.get(name);
        model.addAttribute("form", BuyingWebForm.of(p).withBlankRows(1));
        return receiptForm(model, p);
    }

    @PostMapping("/ricevimenti/{name}/modifica")
    public String updateReceipt(@PathVariable String name, @ModelAttribute("form") BuyingWebForm form,
                                @RequestParam(defaultValue = "bozza") String azione, Model model,
                                RedirectAttributes flash) {
        PurchaseReceipt p = receipts.get(name);
        try {
            receipts.update(name, form.toReceipt(items));
            if ("conferma".equals(azione)) {
                receipts.submit(name, user());
                flash.addFlashAttribute("ok", "Merce ricevuta: il magazzino è aggiornato");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/ricevimenti/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(1);
            return receiptForm(model, p);
        }
    }

    private String receiptForm(Model model, PurchaseReceipt p) {
        model.addAttribute("p", p);
        model.addAttribute("supplierOptions", suppliers.list(null, false));
        lookups.forDocuments(model);
        return "gestionale/acquisti/ricevimento-modulo";
    }

    @PostMapping("/ricevimenti/{name}/conferma")
    public String submitReceipt(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ricevimenti/" + name, flash, () -> receipts.submit(name, user()),
                "Merce ricevuta: il magazzino è aggiornato");
    }

    @PostMapping("/ricevimenti/{name}/annulla")
    @PreAuthorize(OWNER_ONLY)
    public String cancelReceipt(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ricevimenti/" + name, flash, () -> receipts.cancel(name),
                "Annullato: il magazzino e l'ordine sono tornati com'erano");
    }

    @PostMapping("/ricevimenti/{name}/elimina")
    public String deleteReceipt(@PathVariable String name, RedirectAttributes flash) {
        try {
            receipts.delete(name);
            flash.addFlashAttribute("ok", "Bozza " + name + " eliminata");
            return "redirect:/gestionale/ricevimenti";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ricevimenti/" + name;
        }
    }

    /** Reso al fornitore: per ogni riga del ricevimento la quantità che torna indietro. */
    @PostMapping("/ricevimenti/{name}/reso")
    public String returnToSupplier(@PathVariable String name, @RequestParam Map<String, String> params,
                                   RedirectAttributes flash) {
        PurchaseReceipt p = receipts.get(name);
        List<PurchaseReceipt.ReturnRow> rows = new ArrayList<>();
        for (PurchaseReceipt.Item i : p.items()) {
            Double qty = parse(params.get("reso_" + i.name()));
            if (qty == null || qty <= 0) continue;
            rows.add(new PurchaseReceipt.ReturnRow(i.name(), qty, blank(params.get("seriali_" + i.name()))));
        }
        try {
            if (rows.isEmpty()) throw new ValidationError("Indica quanto rendi di almeno un articolo");
            PurchaseReceipt r = receipts.createReturn(name, new PurchaseReceipt.ReturnForm(
                    parseDate(params.get("data")), blank(params.get("motivo")), rows), user());
            flash.addFlashAttribute("ok", "Reso registrato: la merce è uscita dal magazzino");
            return "redirect:/gestionale/ricevimenti/" + r.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ricevimenti/" + name + "#reso";
        }
    }

    // =====================================================================
    // Fatture dei fornitori e pagamenti (titolare)
    // =====================================================================

    @GetMapping("/fatture-fornitori")
    @PreAuthorize(OWNER_ONLY)
    public String invoiceList(@RequestParam(required = false) String stato, @RequestParam(required = false) String fornitore,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dal,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate al,
                              Model model) {
        model.addAttribute("stato", stato);
        model.addAttribute("fornitore", fornitore);
        model.addAttribute("dal", dal);
        model.addAttribute("al", al);
        model.addAttribute("supplierOptions", suppliers.list(null, true));
        model.addAttribute("rows", invoices.list(blank(stato), blank(fornitore), dal, al, 300));
        model.addAttribute("toBill", reports.toBill(blank(fornitore)));
        return "gestionale/acquisti/fatture";
    }

    @GetMapping("/fatture-fornitori/nuova")
    @PreAuthorize(OWNER_ONLY)
    public String newInvoice(@RequestParam(name = "ricevimento", required = false) List<String> ricevimenti,
                             @RequestParam(required = false) String ordine,
                             @RequestParam(required = false) String fornitore, Model model, RedirectAttributes flash) {
        BuyingWebForm form;
        try {
            if (ricevimenti != null && !ricevimenti.isEmpty()) {
                form = BuyingWebForm.of(invoices.fromReceipts(ricevimenti));
            } else if (blank(ordine) != null) {
                form = BuyingWebForm.of(invoices.fromOrder(ordine));
            } else {
                form = new BuyingWebForm();
                form.setSupplier(fornitore);
            }
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-fornitori";
        }
        model.addAttribute("form", form.withBlankRows(form.getRows().isEmpty() ? 4 : 2));
        return invoiceForm(model, null);
    }

    @PostMapping("/fatture-fornitori/nuova")
    @PreAuthorize(OWNER_ONLY)
    public String createInvoice(@ModelAttribute("form") BuyingWebForm form,
                                @RequestParam(defaultValue = "bozza") String azione, Model model,
                                RedirectAttributes flash) {
        try {
            PurchaseInvoice p = invoices.create(form.toInvoice(), user());
            if ("registra".equals(azione)) {
                invoices.submit(p.name(), user());
                flash.addFlashAttribute("ok", "Fattura registrata: è nello scadenzario");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/fatture-fornitori/" + p.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(2);
            return invoiceForm(model, null);
        }
    }

    @GetMapping("/fatture-fornitori/{name}")
    @PreAuthorize(OWNER_ONLY)
    public String invoice(@PathVariable String name, Model model) {
        PurchaseInvoice pi = invoices.get(name);
        model.addAttribute("pi", pi);
        // righe con un prezzo diverso da quello del ricevimento o dell'ordine
        model.addAttribute("diffs", pi.items().stream()
                .filter(i -> i.expectedRate() != null && Math.abs(i.expectedRate() - i.rate()) > 0.00005)
                .map(PurchaseInvoice.Item::name).collect(java.util.stream.Collectors.toSet()));
        model.addAttribute("today", LocalDate.now(clock));
        model.addAttribute("paymentModes", PurchaseInvoice.PAYMENT_MODES);
        return "gestionale/acquisti/fattura";
    }

    @GetMapping("/fatture-fornitori/{name}/modifica")
    @PreAuthorize(OWNER_ONLY)
    public String editInvoice(@PathVariable String name, Model model) {
        PurchaseInvoice p = invoices.get(name);
        model.addAttribute("form", BuyingWebForm.of(p).withBlankRows(2));
        return invoiceForm(model, p);
    }

    @PostMapping("/fatture-fornitori/{name}/modifica")
    @PreAuthorize(OWNER_ONLY)
    public String updateInvoice(@PathVariable String name, @ModelAttribute("form") BuyingWebForm form,
                                @RequestParam(defaultValue = "bozza") String azione, Model model,
                                RedirectAttributes flash) {
        PurchaseInvoice p = invoices.get(name);
        try {
            invoices.update(name, form.toInvoice());
            if ("registra".equals(azione)) {
                invoices.submit(name, user());
                flash.addFlashAttribute("ok", "Fattura registrata: è nello scadenzario");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/fatture-fornitori/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(2);
            return invoiceForm(model, p);
        }
    }

    private String invoiceForm(Model model, PurchaseInvoice p) {
        model.addAttribute("pi", p);
        model.addAttribute("supplierOptions", suppliers.list(null, false));
        model.addAttribute("defaultVat", settings.get().defaultVatRate());
        model.addAttribute("natures", PurchaseInvoice.VAT_NATURES);
        lookups.forDocuments(model);
        return "gestionale/acquisti/fattura-modulo";
    }

    @PostMapping("/fatture-fornitori/{name}/registra")
    @PreAuthorize(OWNER_ONLY)
    public String submitInvoice(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/fatture-fornitori/" + name, flash, () -> invoices.submit(name, user()),
                "Fattura registrata: è nello scadenzario");
    }

    @PostMapping("/fatture-fornitori/{name}/annulla")
    @PreAuthorize(OWNER_ONLY)
    public String cancelInvoice(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/fatture-fornitori/" + name, flash, () -> invoices.cancel(name), "Fattura annullata");
    }

    @PostMapping("/fatture-fornitori/{name}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deleteInvoice(@PathVariable String name, RedirectAttributes flash) {
        try {
            invoices.delete(name);
            flash.addFlashAttribute("ok", "Bozza " + name + " eliminata");
            return "redirect:/gestionale/fatture-fornitori";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-fornitori/" + name;
        }
    }

    @PostMapping("/fatture-fornitori/{name}/pagamenti")
    @PreAuthorize(OWNER_ONLY)
    public String pay(@PathVariable String name,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                      @RequestParam(required = false) Double importo, @RequestParam(required = false) String modo,
                      @RequestParam(required = false) String riferimento, @RequestParam(required = false) String note,
                      RedirectAttributes flash) {
        return action("/gestionale/fatture-fornitori/" + name + "#pagamenti", flash,
                () -> invoices.addPayment(name, new PurchaseInvoice.PaymentForm(data, importo, blank(modo),
                        blank(riferimento), blank(note)), user()),
                "Pagamento registrato");
    }

    @PostMapping("/pagamenti-fornitori/{payment}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deletePayment(@PathVariable String payment, @RequestParam String fattura, RedirectAttributes flash) {
        return action("/gestionale/fatture-fornitori/" + fattura + "#pagamenti", flash,
                () -> invoices.deletePayment(payment), "Pagamento eliminato: il residuo è tornato da pagare");
    }

    // =====================================================================
    // Scadenzario, proposte, analisi
    // =====================================================================

    @GetMapping("/scadenzario")
    @PreAuthorize(OWNER_ONLY)
    public String payables(@RequestParam(required = false) String fornitore, Model model) {
        model.addAttribute("fornitore", fornitore);
        model.addAttribute("supplierOptions", suppliers.list(null, true));
        model.addAttribute("pay", reports.payables(blank(fornitore)));
        return "gestionale/acquisti/scadenzario";
    }

    /** Proposte dal riordino: gli articoli da comprare sotto il livello di riordino. */
    @GetMapping("/proposte-ordine")
    public String proposals(@RequestParam(required = false) String gruppo,
                            @RequestParam(required = false) String magazzino, Model model) {
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("origine", "riordino");
        return proposalsPage(model, reports.reorderProposals(blank(gruppo), blank(magazzino)));
    }

    /** Proposte per le righe "da acquistare" del piano dei fabbisogni. */
    @PostMapping("/proposte-ordine/piano")
    public String planProposals(@ModelAttribute("needs") BuyingWebForm needs, Model model) {
        List<BuyingReports.Need> list = needs.filledRows().stream()
                .filter(r -> r.getItem() != null && r.getQty() != null)
                .map(r -> new BuyingReports.Need(r.getItem().strip(), r.getQty())).toList();
        model.addAttribute("origine", "piano");
        model.addAttribute("magazzino", needs.getWarehouse());
        return proposalsPage(model, reports.proposalsFor(list, blank(needs.getWarehouse())));
    }

    private String proposalsPage(Model model, List<BuyingReports.Proposal> list) {
        model.addAttribute("proposals", list);
        model.addAttribute("form", BuyingWebForm.ofProposals(list));
        model.addAttribute("supplierOptions", suppliers.list(null, false));
        model.addAttribute("groups", lookups.categoryTree());
        lookups.forDocuments(model);
        model.addAttribute("total", list.stream().filter(p -> p.supplier() != null)
                .mapToDouble(BuyingReports.Proposal::amount).sum());
        return "gestionale/acquisti/proposte";
    }

    @PostMapping("/proposte-ordine/crea")
    public String createProposedOrders(@ModelAttribute("form") BuyingWebForm form, RedirectAttributes flash) {
        try {
            List<String> created = reports.createOrders(form.toChoices(), user());
            flash.addFlashAttribute("ok", created.size() == 1
                    ? "Creato l'ordine in bozza " + created.getFirst() + ": controllalo e confermalo"
                    : "Creati " + created.size() + " ordini in bozza (" + String.join(", ", created)
                    + "): controllali e confermali");
            return created.size() == 1 ? "redirect:/gestionale/ordini-fornitori/" + created.getFirst()
                    : "redirect:/gestionale/ordini-fornitori?stato=Draft";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/proposte-ordine";
        }
    }

    @GetMapping("/analisi-acquisti")
    @PreAuthorize(OWNER_ONLY)
    public String analysis(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dal,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate al,
                           @RequestParam(required = false) String fornitore, Model model) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = dal != null ? dal : today.withDayOfYear(1);
        LocalDate to = al != null ? al : today;
        model.addAttribute("dal", from);
        model.addAttribute("al", to);
        model.addAttribute("fornitore", fornitore);
        model.addAttribute("supplierOptions", suppliers.list(null, true));
        List<BuyingReports.BySupplier> bySupplier = reports.bySupplier(from, to);
        model.addAttribute("bySupplier", bySupplier);
        model.addAttribute("byItem", reports.byItem(from, to, blank(fornitore)));
        model.addAttribute("totReceived", bySupplier.stream().mapToDouble(BuyingReports.BySupplier::received).sum());
        model.addAttribute("totInvoiced", bySupplier.stream().mapToDouble(BuyingReports.BySupplier::invoiced).sum());
        model.addAttribute("totPaid", bySupplier.stream().mapToDouble(BuyingReports.BySupplier::paid).sum());
        model.addAttribute("totOrdered", bySupplier.stream().mapToDouble(BuyingReports.BySupplier::ordered).sum());
        return "gestionale/acquisti/analisi";
    }

    // =====================================================================
    // aiuti
    // =====================================================================

    private String action(String back, RedirectAttributes flash, java.util.function.Supplier<?> action, String message) {
        try {
            action.get();
            flash.addFlashAttribute("ok", message);
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:" + back;
    }

    private static String user() {
        return WebModelAdvice.current().subject();
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static Double parse(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Double.parseDouble(s.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new ValidationError("Quantità non valida: " + s);
        }
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.strip());
        } catch (java.time.format.DateTimeParseException e) {
            throw new ValidationError("Data non valida: " + s);
        }
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v).replace('.', ',');
    }
}
