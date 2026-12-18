package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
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
import it.appnegozi.shop.erp.selling.SellingSettings;
import it.appnegozi.shop.erp.selling.CompanyService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

/**
 * Pagine delle vendite: clienti, offerte, ordini dei clienti, DDT e resi, fatture con note di
 * credito e incassi, crediti e analisi. Fatture, crediti e analisi sono del titolare.
 */
@Controller
@RequestMapping("/gestionale")
public class SellingWebController {

    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private final CustomerService customers;
    private final QuotationService quotations;
    private final SalesOrderService orders;
    private final DeliveryNoteService deliveryNotes;
    private final SalesInvoiceService invoices;
    private final SalesReports reports;
    private final SellingSettings settings;
    private final CompanyService company;
    private final Lookups lookups;
    private final Clock clock;

    public SellingWebController(CustomerService customers, QuotationService quotations, SalesOrderService orders,
                                DeliveryNoteService deliveryNotes, SalesInvoiceService invoices, SalesReports reports,
                                SellingSettings settings, CompanyService company, Lookups lookups, Clock clock) {
        this.customers = customers;
        this.quotations = quotations;
        this.orders = orders;
        this.deliveryNotes = deliveryNotes;
        this.invoices = invoices;
        this.reports = reports;
        this.settings = settings;
        this.company = company;
        this.lookups = lookups;
        this.clock = clock;
    }

    // =====================================================================
    // Clienti
    // =====================================================================

    @GetMapping("/clienti")
    public String customerList(@RequestParam(required = false) String q,
                               @RequestParam(defaultValue = "false") boolean tutti, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("tutti", tutti);
        model.addAttribute("rows", customers.list(blank(q), tutti));
        return "gestionale/vendite/clienti";
    }

    @GetMapping("/clienti/nuovo")
    public String newCustomer(Model model) {
        model.addAttribute("form", new Customer.Form(null, null, false, null, null, "IT", null, null, null, null, null,
                null, null, null, null, "0000000", null, 0, false, null, 0.0, null, null, null, false));
        return customerForm(model);
    }

    @PostMapping("/clienti/nuovo")
    public String createCustomer(@ModelAttribute("form") Customer.Form form, Model model, RedirectAttributes flash) {
        try {
            Customer c = customers.create(form);
            flash.addFlashAttribute("ok", "Cliente " + c.customerName() + " salvato");
            return "redirect:/gestionale/clienti/" + c.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            return customerForm(model);
        }
    }

    @GetMapping("/clienti/{name}")
    public String customer(@PathVariable String name, Model model) {
        Customer c = customers.get(name);
        model.addAttribute("c", c);
        model.addAttribute("openOrders", orders.list("open", name, null, 50));
        model.addAttribute("quotationRows", quotations.list(null, name, 10));
        model.addAttribute("ddtRows", deliveryNotes.list(null, name, null, 20));
        if (WebModelAdvice.current().isOwner()) {
            model.addAttribute("invoiceRows", invoices.list(null, null, name, 20));
            model.addAttribute("receivables", reports.receivables(name));
        }
        model.addAttribute("missing", SalesInvoiceService.missingForInvoice(c));
        return "gestionale/vendite/cliente";
    }

    @GetMapping("/clienti/{name}/modifica")
    public String editCustomer(@PathVariable String name, Model model) {
        Customer c = customers.get(name);
        model.addAttribute("c", c);
        model.addAttribute("form", new Customer.Form(c.name(), c.customerName(), c.individual(), c.firstName(),
                c.lastName(), c.country(), c.taxId(), c.fiscalCode(), c.addressLine(), c.pincode(), c.city(),
                c.province(), c.email(), c.phone(), c.pec(), c.sdiCode(), c.contactPerson(), c.paymentDays(),
                c.paymentEndOfMonth(), c.paymentMode(), c.discountPct(), c.priceList(), c.creditLimit(), c.notes(),
                c.disabled()));
        return customerForm(model);
    }

    @PostMapping("/clienti/{name}/modifica")
    public String updateCustomer(@PathVariable String name, @ModelAttribute("form") Customer.Form form, Model model,
                                 RedirectAttributes flash) {
        Customer c = customers.get(name);
        try {
            customers.update(name, form);
            flash.addFlashAttribute("ok", "Modifiche salvate");
            return "redirect:/gestionale/clienti/" + name;
        } catch (ValidationError e) {
            model.addAttribute("c", c);
            model.addAttribute("error", e.getMessage());
            return customerForm(model);
        }
    }

    private String customerForm(Model model) {
        model.addAttribute("paymentModes", Customer.PAYMENT_MODES);
        model.addAttribute("priceLists", lookups.sellingPriceLists());
        return "gestionale/vendite/cliente-modulo";
    }

    @PostMapping("/clienti/{name}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deleteCustomer(@PathVariable String name, RedirectAttributes flash) {
        try {
            customers.delete(name);
            flash.addFlashAttribute("ok", "Cliente " + name + " eliminato");
            return "redirect:/gestionale/clienti";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/clienti/" + name;
        }
    }

    // =====================================================================
    // Offerte
    // =====================================================================

    @GetMapping("/offerte")
    public String quotationList(@RequestParam(required = false) String stato,
                                @RequestParam(required = false) String cliente, Model model) {
        model.addAttribute("stato", stato);
        model.addAttribute("cliente", cliente);
        model.addAttribute("customerOptions", customers.list(null, true));
        model.addAttribute("rows", quotations.list(blank(stato), blank(cliente), 200));
        return "gestionale/vendite/offerte";
    }

    @GetMapping("/offerte/nuova")
    public String newQuotation(@RequestParam(required = false) String cliente, Model model) {
        SellingWebForm form = new SellingWebForm();
        form.setCustomer(cliente);
        form.setDate(LocalDate.now(clock));
        form.setSecondDate(LocalDate.now(clock).plusDays(QuotationService.DEFAULT_VALIDITY_DAYS));
        model.addAttribute("form", form.withBlankRows(5));
        return docForm(model, "offerta", null);
    }

    @PostMapping("/offerte/nuova")
    public String createQuotation(@ModelAttribute("form") SellingWebForm form, Model model, RedirectAttributes flash) {
        try {
            Quotation q = quotations.create(form.toQuotation(), user());
            flash.addFlashAttribute("ok", "Offerta salvata in bozza");
            return "redirect:/gestionale/offerte/" + q.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return docForm(model, "offerta", null);
        }
    }

    @GetMapping("/offerte/{name}")
    public String quotation(@PathVariable String name, Model model) {
        Quotation q = quotations.get(name);
        model.addAttribute("q", q);
        model.addAttribute("c", customers.get(q.customer()));
        model.addAttribute("expired", q.expiredOn(LocalDate.now(clock)));
        model.addAttribute("vatSummary", vatSummary(q.items().stream()
                .map(i -> new it.appnegozi.shop.erp.selling.Vat.Amount(i.vatRate(), i.vatNature(), i.amount())).toList()));
        return "gestionale/vendite/offerta";
    }

    @GetMapping("/offerte/{name}/modifica")
    public String editQuotation(@PathVariable String name, Model model) {
        Quotation q = quotations.get(name);
        model.addAttribute("form", SellingWebForm.of(q).withBlankRows(3));
        return docForm(model, "offerta", q.name());
    }

    @PostMapping("/offerte/{name}/modifica")
    public String updateQuotation(@PathVariable String name, @ModelAttribute("form") SellingWebForm form, Model model,
                                  RedirectAttributes flash) {
        try {
            quotations.update(name, form.toQuotation());
            flash.addFlashAttribute("ok", "Offerta salvata");
            return "redirect:/gestionale/offerte/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return docForm(model, "offerta", name);
        }
    }

    @PostMapping("/offerte/{name}/stato")
    public String quotationStatus(@PathVariable String name, @RequestParam String stato,
                                  @RequestParam(required = false) String motivo, RedirectAttributes flash) {
        String message = switch (stato) {
            case "Open" -> "Offerta segnata come inviata al cliente";
            case "Lost" -> "Offerta segnata come rifiutata";
            default -> "Offerta riportata in bozza";
        };
        return action("/gestionale/offerte/" + name, flash, () -> quotations.setStatus(name, stato, motivo), message);
    }

    @PostMapping("/offerte/{name}/ordine")
    public String quotationToOrder(@PathVariable String name, RedirectAttributes flash) {
        try {
            SalesOrder o = orders.fromQuotation(name, null, user());
            flash.addFlashAttribute("ok", "Offerta accettata: ecco l'ordine in bozza, controllalo e confermalo");
            return "redirect:/gestionale/ordini-clienti/" + o.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/offerte/" + name;
        }
    }

    @PostMapping("/offerte/{name}/elimina")
    public String deleteQuotation(@PathVariable String name, RedirectAttributes flash) {
        try {
            quotations.delete(name);
            flash.addFlashAttribute("ok", "Offerta " + name + " eliminata");
            return "redirect:/gestionale/offerte";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/offerte/" + name;
        }
    }

    // =====================================================================
    // Ordini dei clienti
    // =====================================================================

    /** {@code vista}: ordini, oppure righe (merce da consegnare, riga per riga). */
    @GetMapping("/ordini-clienti")
    public String orderList(@RequestParam(required = false) String stato, @RequestParam(required = false) String cliente,
                            @RequestParam(required = false) String articolo,
                            @RequestParam(defaultValue = "ordini") String vista, Model model) {
        model.addAttribute("stato", stato);
        model.addAttribute("cliente", cliente);
        model.addAttribute("articolo", articolo);
        model.addAttribute("vista", vista);
        model.addAttribute("customerOptions", customers.list(null, true));
        if ("righe".equals(vista)) {
            model.addAttribute("pending", reports.toDeliver().stream()
                    .filter(r -> blank(cliente) == null || r.customer().equals(cliente))
                    .filter(r -> blank(articolo) == null || r.itemCode().equalsIgnoreCase(articolo.strip()))
                    .toList());
        } else {
            model.addAttribute("rows", orders.list(blank(stato), blank(cliente), blank(articolo), 200));
        }
        return "gestionale/vendite/ordini";
    }

    @GetMapping("/ordini-clienti/nuovo")
    public String newOrder(@RequestParam(required = false) String cliente, Model model) {
        SellingWebForm form = new SellingWebForm();
        form.setCustomer(cliente);
        form.setDate(LocalDate.now(clock));
        model.addAttribute("form", form.withBlankRows(5));
        return docForm(model, "ordine", null);
    }

    @PostMapping("/ordini-clienti/nuovo")
    public String createOrder(@ModelAttribute("form") SellingWebForm form, @RequestParam(defaultValue = "bozza") String azione,
                              Model model, RedirectAttributes flash) {
        try {
            SalesOrder o = orders.create(form.toOrder(), user());
            if ("conferma".equals(azione)) {
                orders.submit(o.name(), user());
                flash.addFlashAttribute("ok", "Ordine confermato: la merce è impegnata per il cliente");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/ordini-clienti/" + o.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return docForm(model, "ordine", null);
        }
    }

    @GetMapping("/ordini-clienti/{name}")
    public String order(@PathVariable String name, Model model) {
        SalesOrder o = orders.get(name);
        model.addAttribute("o", o);
        model.addAttribute("c", customers.get(o.customer()));
        model.addAttribute("today", LocalDate.now(clock));
        model.addAttribute("ddtRows", deliveryNotes.list(null, o.customer(), null, 200).stream()
                .filter(d -> d.orders() != null && List.of(d.orders().split(", ")).contains(name)).toList());
        if (WebModelAdvice.current().isOwner()) {
            model.addAttribute("invoiceRows", invoices.list(null, null, o.customer(), 200).stream()
                    .filter(i -> invoices.get(i.name()).items().stream().anyMatch(x -> name.equals(x.salesOrder())))
                    .toList());
        }
        model.addAttribute("vatSummary", vatSummary(o.items().stream()
                .map(i -> new it.appnegozi.shop.erp.selling.Vat.Amount(i.vatRate(), i.vatNature(), i.amount())).toList()));
        return "gestionale/vendite/ordine";
    }

    @GetMapping("/ordini-clienti/{name}/modifica")
    public String editOrder(@PathVariable String name, Model model) {
        SalesOrder o = orders.get(name);
        model.addAttribute("form", SellingWebForm.of(o).withBlankRows(3));
        return docForm(model, "ordine", name);
    }

    @PostMapping("/ordini-clienti/{name}/modifica")
    public String updateOrder(@PathVariable String name, @ModelAttribute("form") SellingWebForm form,
                              @RequestParam(defaultValue = "bozza") String azione, Model model, RedirectAttributes flash) {
        try {
            orders.update(name, form.toOrder());
            if ("conferma".equals(azione)) {
                orders.submit(name, user());
                flash.addFlashAttribute("ok", "Ordine confermato: la merce è impegnata per il cliente");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata");
            }
            return "redirect:/gestionale/ordini-clienti/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return docForm(model, "ordine", name);
        }
    }

    @PostMapping("/ordini-clienti/{name}/conferma")
    public String submitOrder(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ordini-clienti/" + name, flash, () -> orders.submit(name, user()),
                "Ordine confermato: la merce è impegnata per il cliente");
    }

    @PostMapping("/ordini-clienti/{name}/chiudi")
    public String closeOrder(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ordini-clienti/" + name, flash, () -> orders.close(name, user()),
                "Ordine chiuso a saldo: quello che resta non si consegna più");
    }

    @PostMapping("/ordini-clienti/{name}/riapri")
    public String reopenOrder(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ordini-clienti/" + name, flash, () -> orders.reopen(name), "Ordine riaperto");
    }

    @PostMapping("/ordini-clienti/{name}/annulla")
    @PreAuthorize(OWNER_ONLY)
    public String cancelOrder(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ordini-clienti/" + name, flash, () -> orders.cancel(name), "Ordine annullato");
    }

    @PostMapping("/ordini-clienti/{name}/elimina")
    public String deleteOrder(@PathVariable String name, RedirectAttributes flash) {
        try {
            orders.delete(name);
            flash.addFlashAttribute("ok", "Ordine " + name + " eliminato");
            return "redirect:/gestionale/ordini-clienti";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ordini-clienti/" + name;
        }
    }

    /** Prepara il DDT in bozza con quello che resta da consegnare e apre il modulo. */
    @PostMapping("/ordini-clienti/{name}/ddt")
    public String orderToDeliveryNote(@PathVariable String name, RedirectAttributes flash) {
        try {
            DeliveryNote d = deliveryNotes.fromOrders(List.of(name), user());
            flash.addFlashAttribute("ok", "DDT preparato: controlla quantità, colli e trasporto, poi emettilo");
            return "redirect:/gestionale/ddt/" + d.name() + "/modifica";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ordini-clienti/" + name;
        }
    }

    @PostMapping("/ordini-clienti/{name}/fattura")
    @PreAuthorize(OWNER_ONLY)
    public String orderToInvoice(@PathVariable String name, RedirectAttributes flash) {
        try {
            SalesInvoice i = invoices.fromSalesOrder(name, user());
            flash.addFlashAttribute("ok", "Fattura accompagnatoria preparata in bozza: all'emissione scarica il magazzino");
            return "redirect:/gestionale/fatture-clienti/" + i.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ordini-clienti/" + name;
        }
    }

    // =====================================================================
    // DDT e resi
    // =====================================================================

    @GetMapping("/ddt")
    public String deliveryNoteList(@RequestParam(required = false) String stato,
                                   @RequestParam(required = false) String cliente,
                                   @RequestParam(required = false) String mese, Model model, RedirectAttributes flash) {
        model.addAttribute("stato", stato);
        model.addAttribute("cliente", cliente);
        model.addAttribute("mese", mese);
        model.addAttribute("customerOptions", customers.list(null, true));
        model.addAttribute("rows", deliveryNotes.list(blank(stato), blank(cliente), blank(mese), 300));
        model.addAttribute("ordersToDeliver", orders.list("to_deliver", null, null, 100));
        model.addAttribute("lastMonth", YearMonth.now(clock).minusMonths(LocalDate.now(clock).getDayOfMonth() <= 15 ? 1 : 0));
        return "gestionale/vendite/ddt";
    }

    /** DDT nuovo: da ordini scelti (preparato in bozza) oppure scritto a mano. */
    @GetMapping("/ddt/nuovo")
    public String newDeliveryNote(@RequestParam(name = "ordine", required = false) List<String> ordini,
                                  @RequestParam(required = false) String cliente, Model model, RedirectAttributes flash) {
        if (ordini != null && !ordini.isEmpty()) {
            try {
                DeliveryNote d = deliveryNotes.fromOrders(ordini, user());
                flash.addFlashAttribute("ok", "DDT preparato: controlla quantità, colli e trasporto, poi emettilo");
                return "redirect:/gestionale/ddt/" + d.name() + "/modifica";
            } catch (ValidationError e) {
                flash.addFlashAttribute("error", e.getMessage());
                return "redirect:/gestionale/ddt";
            }
        }
        SellingWebForm form = new SellingWebForm();
        form.setCustomer(cliente);
        form.setDate(LocalDate.now(clock));
        form.setTransportReason("Vendita");
        form.setTransportBy("Mittente");
        model.addAttribute("form", form.withBlankRows(5));
        return deliveryNoteForm(model, null);
    }

    @PostMapping("/ddt/nuovo")
    public String createDeliveryNote(@ModelAttribute("form") SellingWebForm form,
                                     @RequestParam(defaultValue = "bozza") String azione, Model model,
                                     RedirectAttributes flash) {
        try {
            DeliveryNote d = deliveryNotes.create(form.toDeliveryNote(), user());
            if ("emetti".equals(azione)) {
                d = deliveryNotes.submit(d.name(), user());
                flash.addFlashAttribute("ok", "DDT " + d.name() + " emesso: la merce è uscita dal magazzino");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata: il numero arriva all'emissione");
            }
            return "redirect:/gestionale/ddt/" + d.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return deliveryNoteForm(model, null);
        }
    }

    @GetMapping("/ddt/{name}")
    public String deliveryNote(@PathVariable String name, Model model) {
        DeliveryNote d = deliveryNotes.get(name);
        model.addAttribute("d", d);
        model.addAttribute("c", customers.get(d.customer()));
        model.addAttribute("company", company.get());
        model.addAttribute("returns", d.isReturn() ? List.of()
                : deliveryNotes.list("returns", d.customer(), null, 200).stream()
                .filter(r -> name.equals(deliveryNotes.get(r.name()).returnAgainst())).toList());
        if (WebModelAdvice.current().isOwner()) {
            model.addAttribute("invoiceRows", invoices.list(null, null, d.customer(), 300).stream()
                    .filter(i -> i.deliveryNotes() != null && List.of(i.deliveryNotes().split(", ")).contains(name))
                    .toList());
        }
        return "gestionale/vendite/ddt-dettaglio";
    }

    @GetMapping("/ddt/{name}/modifica")
    public String editDeliveryNote(@PathVariable String name, Model model) {
        DeliveryNote d = deliveryNotes.get(name);
        SellingWebForm form = SellingWebForm.of(d, lineInfo(d));
        model.addAttribute("form", d.isReturn() || d.items().stream().anyMatch(i -> i.soDetail() != null)
                ? form.withoutBlankRows() : form.withBlankRows(3));
        return deliveryNoteForm(model, d);
    }

    @PostMapping("/ddt/{name}/modifica")
    public String updateDeliveryNote(@PathVariable String name, @ModelAttribute("form") SellingWebForm form,
                                     @RequestParam(defaultValue = "bozza") String azione, Model model,
                                     RedirectAttributes flash) {
        DeliveryNote d = deliveryNotes.get(name);
        try {
            deliveryNotes.update(name, form.toDeliveryNote());
            if ("emetti".equals(azione)) {
                DeliveryNote done = deliveryNotes.submit(name, user());
                flash.addFlashAttribute("ok", (done.isReturn() ? "Reso " + done.name() + " registrato: la merce è rientrata"
                        : "DDT " + done.name() + " emesso: la merce è uscita dal magazzino"));
                return "redirect:/gestionale/ddt/" + done.name();
            }
            flash.addFlashAttribute("ok", "Bozza salvata");
            return "redirect:/gestionale/ddt/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            if (!d.isReturn()) form.withBlankRows(1);
            return deliveryNoteForm(model, d);
        }
    }

    /** Per le righe collegate: "SAL-ORD-2026-00001 · ordinati 6, consegnati 4" o "reso di 4 Pz". */
    private java.util.function.Function<DeliveryNote.Item, String> lineInfo(DeliveryNote d) {
        Map<UUID, String> info = new HashMap<>();
        if (d.isReturn()) {
            for (DeliveryNote.Item o : deliveryNotes.get(d.returnAgainst()).items()) {
                info.put(o.name(), "DDT " + d.returnAgainst() + " · consegnati " + num(o.qty()) + " " + o.uom()
                        + (o.returnedQty() > 0 ? ", già resi " + num(o.returnedQty()) : ""));
            }
            return i -> i.returnOf() == null ? null : info.get(i.returnOf());
        }
        for (DeliveryNote.Item i : d.items()) {
            if (i.soDetail() != null) {
                SalesOrder o = orders.get(i.salesOrder());
                o.items().stream().filter(x -> x.name().equals(i.soDetail())).findFirst().ifPresent(x ->
                        info.put(i.soDetail(), o.name() + " · ordinati " + num(x.qty()) + " " + x.uom()
                                + (x.deliveredQty() > 0 ? ", consegnati " + num(x.deliveredQty()) : "")
                                + " · disponibili " + num(x.actualQty())));
            }
        }
        return i -> i.soDetail() == null ? null : info.get(i.soDetail());
    }

    private String deliveryNoteForm(Model model, DeliveryNote d) {
        model.addAttribute("d", d);
        model.addAttribute("customerOptions", customers.list(null, false));
        model.addAttribute("reasons", DeliveryNote.REASONS.stream().filter(r -> !"Reso".equals(r)).toList());
        model.addAttribute("transportBy", DeliveryNote.TRANSPORT_BY);
        model.addAttribute("defaultVat", settings.get().defaultVatRate());
        lookups.forDocuments(model);
        return "gestionale/vendite/ddt-modulo";
    }

    @PostMapping("/ddt/{name}/emetti")
    public String submitDeliveryNote(@PathVariable String name, RedirectAttributes flash) {
        try {
            DeliveryNote d = deliveryNotes.submit(name, user());
            flash.addFlashAttribute("ok", d.isReturn() ? "Reso registrato: la merce è rientrata"
                    : "DDT " + d.name() + " emesso: la merce è uscita dal magazzino");
            return "redirect:/gestionale/ddt/" + d.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ddt/" + name;
        }
    }

    @PostMapping("/ddt/{name}/riapri")
    @PreAuthorize(OWNER_ONLY)
    public String reopenDeliveryNote(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ddt/" + name, flash, () -> deliveryNotes.reopen(name),
                "DDT riaperto con il suo numero: la merce è rientrata in magazzino");
    }

    @PostMapping("/ddt/{name}/annulla")
    @PreAuthorize(OWNER_ONLY)
    public String cancelDeliveryNote(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/ddt/" + name, flash, () -> deliveryNotes.cancel(name),
                "DDT annullato: il numero resta, la merce è rientrata");
    }

    @PostMapping("/ddt/{name}/reso")
    public String deliveryNoteReturn(@PathVariable String name, RedirectAttributes flash) {
        try {
            DeliveryNote r = deliveryNotes.makeReturn(name, user());
            flash.addFlashAttribute("ok", "Reso preparato: indica quanto è tornato e registralo");
            return "redirect:/gestionale/ddt/" + r.name() + "/modifica";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ddt/" + name;
        }
    }

    @PostMapping("/ddt/{name}/elimina")
    public String deleteDeliveryNote(@PathVariable String name, RedirectAttributes flash) {
        try {
            deliveryNotes.delete(name);
            flash.addFlashAttribute("ok", "Bozza eliminata");
            return "redirect:/gestionale/ddt";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/ddt/" + name;
        }
    }

    // =====================================================================
    // Fatture ai clienti (titolare)
    // =====================================================================

    @GetMapping("/fatture-clienti")
    @PreAuthorize(OWNER_ONLY)
    public String invoiceList(@RequestParam(required = false) String stato, @RequestParam(required = false) String tipo,
                              @RequestParam(required = false) String cliente, Model model) {
        model.addAttribute("stato", stato);
        model.addAttribute("tipo", tipo);
        model.addAttribute("cliente", cliente);
        model.addAttribute("customerOptions", customers.list(null, true));
        model.addAttribute("rows", invoices.list(blank(stato), blank(tipo), blank(cliente), 300));
        var toBill = deliveryNotes.list("To Bill", null, null, 300);
        model.addAttribute("toBill", toBill);
        model.addAttribute("today", LocalDate.now(clock));
        // si propone il mese del DDT più vecchio ancora da fatturare: è il primo da chiudere
        model.addAttribute("lastMonth", toBill.stream().map(d -> YearMonth.from(d.postingDate())).min(YearMonth::compareTo)
                .orElse(YearMonth.now(clock)));
        model.addAttribute("missingCompany", company.get().missingForInvoice());
        return "gestionale/vendite/fatture";
    }

    /** Fattura differita dai DDT scelti (dall'elenco dei DDT da fatturare). */
    @PostMapping("/fatture-clienti/da-ddt")
    @PreAuthorize(OWNER_ONLY)
    public String invoiceFromDeliveryNotes(@RequestParam(name = "ddt", required = false) List<String> ddt,
                                           @RequestParam(required = false)
                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                                           RedirectAttributes flash) {
        try {
            SalesInvoice i = invoices.fromDeliveryNotes(ddt, data, user());
            flash.addFlashAttribute("ok", "Fattura differita preparata in bozza: controllala ed emettila");
            return "redirect:/gestionale/fatture-clienti/" + i.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-clienti";
        }
    }

    /** Fatturazione differita del mese: una bozza per cliente. */
    @PostMapping("/fatture-clienti/mese")
    @PreAuthorize(OWNER_ONLY)
    public String billMonth(@RequestParam String mese,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                            RedirectAttributes flash) {
        try {
            List<String> created = invoices.billMonth(mese, data, user());
            flash.addFlashAttribute("ok", created.size() == 1 ? "Preparata 1 fattura differita in bozza"
                    : "Preparate " + created.size() + " fatture differite in bozza: controllale ed emettile");
            return "redirect:/gestionale/fatture-clienti?stato=Draft";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-clienti";
        }
    }

    @GetMapping("/fatture-clienti/nuova")
    @PreAuthorize(OWNER_ONLY)
    public String newInvoice(@RequestParam(required = false) String cliente, Model model) {
        SellingWebForm form = new SellingWebForm();
        form.setCustomer(cliente);
        form.setDate(LocalDate.now(clock));
        model.addAttribute("form", form.withBlankRows(5));
        return invoiceForm(model, null);
    }

    @PostMapping("/fatture-clienti/nuova")
    @PreAuthorize(OWNER_ONLY)
    public String createInvoice(@ModelAttribute("form") SellingWebForm form,
                                @RequestParam(defaultValue = "bozza") String azione, Model model,
                                RedirectAttributes flash) {
        try {
            SalesInvoice i = invoices.create(form.toInvoice(), user());
            if ("emetti".equals(azione)) {
                i = invoices.submit(i.name(), user());
                flash.addFlashAttribute("ok", "Fattura " + i.name() + " emessa");
            } else {
                flash.addFlashAttribute("ok", "Bozza salvata: il numero arriva all'emissione");
            }
            return "redirect:/gestionale/fatture-clienti/" + i.name();
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            form.withBlankRows(3);
            return invoiceForm(model, null);
        }
    }

    @GetMapping("/fatture-clienti/{name}")
    @PreAuthorize(OWNER_ONLY)
    public String invoice(@PathVariable String name, Model model) {
        SalesInvoice i = invoices.get(name);
        model.addAttribute("i", i);
        model.addAttribute("c", customers.get(i.customer()));
        model.addAttribute("company", company.get());
        model.addAttribute("today", LocalDate.now(clock));
        model.addAttribute("paymentStatus", i.paymentStatus(LocalDate.now(clock)));
        model.addAttribute("creditNotes", invoices.list(null, "TD04", i.customer(), 300).stream()
                .filter(n -> name.equals(invoices.get(n.name()).returnAgainst())).toList());
        model.addAttribute("paymentModes", SalesInvoiceService.PAYMENT_MODES);
        return "gestionale/vendite/fattura";
    }

    @GetMapping("/fatture-clienti/{name}/modifica")
    @PreAuthorize(OWNER_ONLY)
    public String editInvoice(@PathVariable String name, Model model) {
        SalesInvoice i = invoices.get(name);
        SellingWebForm form = SellingWebForm.of(i);
        model.addAttribute("form", SalesInvoice.TD01.equals(i.documentType()) && !i.updateStock()
                && i.items().stream().noneMatch(x -> x.soDetail() != null) ? form.withBlankRows(3) : form.withoutBlankRows());
        return invoiceForm(model, i);
    }

    @PostMapping("/fatture-clienti/{name}/modifica")
    @PreAuthorize(OWNER_ONLY)
    public String updateInvoice(@PathVariable String name, @ModelAttribute("form") SellingWebForm form,
                                @RequestParam(defaultValue = "bozza") String azione, Model model,
                                RedirectAttributes flash) {
        SalesInvoice i = invoices.get(name);
        try {
            invoices.update(name, form.toInvoice());
            if ("emetti".equals(azione)) {
                SalesInvoice done = invoices.submit(name, user());
                flash.addFlashAttribute("ok", done.documentLabel() + " " + done.name() + " emessa");
                return "redirect:/gestionale/fatture-clienti/" + done.name();
            }
            flash.addFlashAttribute("ok", "Bozza salvata");
            return "redirect:/gestionale/fatture-clienti/" + name;
        } catch (ValidationError e) {
            model.addAttribute("error", e.getMessage());
            return invoiceForm(model, i);
        }
    }

    private String invoiceForm(Model model, SalesInvoice i) {
        model.addAttribute("i", i);
        model.addAttribute("customerOptions", customers.list(null, false));
        model.addAttribute("paymentModes", Customer.PAYMENT_MODES);
        model.addAttribute("defaultVat", settings.get().defaultVatRate());
        model.addAttribute("natures", it.appnegozi.shop.erp.buying.PurchaseInvoice.VAT_NATURES);
        lookups.forDocuments(model);
        return "gestionale/vendite/fattura-modulo";
    }

    @PostMapping("/fatture-clienti/{name}/emetti")
    @PreAuthorize(OWNER_ONLY)
    public String submitInvoice(@PathVariable String name, RedirectAttributes flash) {
        try {
            SalesInvoice i = invoices.submit(name, user());
            flash.addFlashAttribute("ok", i.documentLabel() + " " + i.name() + " emessa: scarica il file XML per lo SDI");
            return "redirect:/gestionale/fatture-clienti/" + i.name();
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-clienti/" + name;
        }
    }

    @PostMapping("/fatture-clienti/{name}/riapri")
    @PreAuthorize(OWNER_ONLY)
    public String reopenInvoice(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/fatture-clienti/" + name, flash, () -> invoices.reopen(name),
                "Fattura riaperta in bozza con il suo numero");
    }

    @PostMapping("/fatture-clienti/{name}/annulla")
    @PreAuthorize(OWNER_ONLY)
    public String cancelInvoice(@PathVariable String name, RedirectAttributes flash) {
        return action("/gestionale/fatture-clienti/" + name, flash, () -> invoices.cancel(name),
                "Fattura annullata: il numero resta");
    }

    @PostMapping("/fatture-clienti/{name}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deleteInvoice(@PathVariable String name, RedirectAttributes flash) {
        try {
            invoices.delete(name);
            flash.addFlashAttribute("ok", "Bozza eliminata");
            return "redirect:/gestionale/fatture-clienti";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-clienti/" + name;
        }
    }

    @PostMapping("/fatture-clienti/{name}/nota-credito")
    @PreAuthorize(OWNER_ONLY)
    public String creditNote(@PathVariable String name, RedirectAttributes flash) {
        try {
            SalesInvoice n = invoices.creditNote(name, user());
            flash.addFlashAttribute("ok", "Nota di credito preparata: lascia solo le righe e le quantità da stornare");
            return "redirect:/gestionale/fatture-clienti/" + n.name() + "/modifica";
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/gestionale/fatture-clienti/" + name;
        }
    }

    @PostMapping("/fatture-clienti/{name}/inviata")
    @PreAuthorize(OWNER_ONLY)
    public String markSent(@PathVariable String name, @RequestParam(defaultValue = "true") boolean inviata,
                           RedirectAttributes flash) {
        return action("/gestionale/fatture-clienti/" + name, flash, () -> invoices.markSent(name, inviata),
                inviata ? "Segnata come inviata allo SDI: da ora si corregge solo con una nota di credito"
                        : "Tolto il segno di invio allo SDI");
    }

    @GetMapping("/fatture-clienti/{name}/xml")
    @PreAuthorize(OWNER_ONLY)
    public ResponseEntity<byte[]> invoiceXml(@PathVariable String name) {
        SalesInvoiceService.XmlFile file = invoices.xml(name);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.content().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/fatture-clienti/{name}/incassi")
    @PreAuthorize(OWNER_ONLY)
    public String addPayment(@PathVariable String name,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                             @RequestParam(required = false) String importo, @RequestParam(required = false) String modo,
                             @RequestParam(required = false) String riferimento, RedirectAttributes flash) {
        return action("/gestionale/fatture-clienti/" + name + "#incassi", flash,
                () -> invoices.addPayment(name, new SalesInvoice.PaymentForm(data, parse(importo), modo, riferimento,
                        null), user()), "Incasso registrato");
    }

    @PostMapping("/incassi/{payment}/elimina")
    @PreAuthorize(OWNER_ONLY)
    public String deletePayment(@PathVariable String payment, @RequestParam String fattura, RedirectAttributes flash) {
        return action("/gestionale/fatture-clienti/" + fattura + "#incassi", flash, () -> invoices.deletePayment(payment),
                "Incasso eliminato");
    }

    // =====================================================================
    // Crediti e analisi (titolare)
    // =====================================================================

    @GetMapping("/crediti")
    @PreAuthorize(OWNER_ONLY)
    public String receivables(@RequestParam(required = false) String cliente, Model model) {
        model.addAttribute("cliente", cliente);
        model.addAttribute("customerOptions", customers.list(null, true));
        model.addAttribute("aging", reports.aging());
        List<SalesReports.Receivable> rows = reports.receivables(blank(cliente));
        model.addAttribute("rows", rows);
        model.addAttribute("total", rows.stream().mapToDouble(SalesReports.Receivable::outstandingAmount).sum());
        model.addAttribute("overdue", rows.stream().filter(r -> r.daysOverdue() > 0 && r.outstandingAmount() > 0)
                .mapToDouble(SalesReports.Receivable::outstandingAmount).sum());
        return "gestionale/vendite/crediti";
    }

    @GetMapping("/analisi-vendite")
    @PreAuthorize(OWNER_ONLY)
    public String analysis(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dal,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate al,
                           Model model) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = dal != null ? dal : today.withDayOfYear(1);
        LocalDate to = al != null ? al : today;
        model.addAttribute("dal", from);
        model.addAttribute("al", to);
        List<SalesReports.Sales> byCustomer = reports.sales(from, to, "customer");
        model.addAttribute("byCustomer", byCustomer);
        model.addAttribute("byItem", reports.sales(from, to, "item"));
        double net = byCustomer.stream().mapToDouble(SalesReports.Sales::netAmount).sum();
        double margin = byCustomer.stream().mapToDouble(SalesReports.Sales::margin).sum();
        model.addAttribute("totNet", net);
        model.addAttribute("totCost", byCustomer.stream().mapToDouble(SalesReports.Sales::cost).sum());
        model.addAttribute("totMargin", margin);
        model.addAttribute("totPct", net == 0 ? 0 : Math.round(1000 * margin / net) / 10.0);
        model.addAttribute("overview", reports.overview());
        return "gestionale/vendite/analisi";
    }

    // =====================================================================
    // aiuti
    // =====================================================================

    /** Modulo di offerta e ordine: stesse righe, l'ordine ha in più magazzino e consegna. */
    private String docForm(Model model, String kind, String name) {
        model.addAttribute("kind", kind);
        model.addAttribute("docName", name);
        model.addAttribute("customerOptions", customers.list(null, false));
        model.addAttribute("defaultVat", settings.get().defaultVatRate());
        lookups.forDocuments(model);
        return "gestionale/vendite/documento-modulo";
    }

    private static List<it.appnegozi.shop.erp.selling.Vat.Line> vatSummary(
            List<it.appnegozi.shop.erp.selling.Vat.Amount> amounts) {
        return it.appnegozi.shop.erp.selling.Vat.summary(amounts);
    }

    private String action(String back, RedirectAttributes flash, Supplier<?> action, String message) {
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
            String v = s.strip();
            if (v.contains(",")) v = v.replace(".", "").replace(',', '.');
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            throw new ValidationError("Importo non valido: " + s);
        }
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v).replace('.', ',');
    }
}
