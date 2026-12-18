/*
 * Ispirato a ERPNext (erpnext/accounts/doctype/purchase_invoice/purchase_invoice.py: validate,
 * on_submit, on_cancel, update_billing_status; erpnext/accounts/party.py: get_due_date;
 * payment_entry.py per i pagamenti e il residuo). Copyright (c) Frappe Technologies Pvt. Ltd. and
 * Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: regole dell'MVP "SGA" (data di registrazione non prima della fattura, natura IVA
 * per le righe al 0 %, totale positivo, pagamento non oltre il residuo, niente eliminazione con
 * pagamenti) e controllo dei duplicati della sua roadmap; senza scritture contabili.
 */
package it.appnegozi.shop.erp.buying;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NamingSeries;
import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Fatture dei fornitori e pagamenti. */
@Service
public class PurchaseInvoiceService {

    public static final String NAMING_SERIES = "ACC-PINV-.YYYY.-";
    public static final String PAYMENT_SERIES = "ACC-PAY-.YYYY.-";

    private final PurchaseInvoiceRepository repository;
    private final PurchaseReceiptRepository receipts;
    private final PurchaseOrderRepository orders;
    private final SupplierService suppliers;
    private final ItemRepository items;
    private final BuyingSettings settings;
    private final NamingSeries naming;
    private final Clock clock;

    public PurchaseInvoiceService(PurchaseInvoiceRepository repository, PurchaseReceiptRepository receipts,
                                  PurchaseOrderRepository orders, SupplierService suppliers, ItemRepository items,
                                  BuyingSettings settings, NamingSeries naming, Clock clock) {
        this.repository = repository;
        this.receipts = receipts;
        this.orders = orders;
        this.suppliers = suppliers;
        this.items = items;
        this.settings = settings;
        this.naming = naming;
        this.clock = clock;
    }

    public PurchaseInvoice get(String name) {
        return repository.find(name, today()).orElseThrow(() -> new DocumentNotFound("Fattura del fornitore", name));
    }

    public List<PurchaseInvoice.Summary> list(String state, String supplier, LocalDate from, LocalDate to, int limit) {
        return repository.list(blankToNull(state), blankToNull(supplier), from, to, today(),
                Math.min(Math.max(limit, 1), 500));
    }

    // =====================================================================
    // da ricevimenti e ordini
    // =====================================================================

    /** {@code make_purchase_invoice}: quello che resta da fatturare dei ricevimenti indicati. */
    public PurchaseInvoice.Form fromReceipts(List<String> names) {
        if (names == null || names.isEmpty()) {
            throw new ValidationError("Scegli almeno un ricevimento");
        }
        String supplier = null;
        List<PurchaseInvoice.Row> rows = new ArrayList<>();
        for (String n : new LinkedHashSet<>(names)) {
            PurchaseReceipt p = receipts.find(n).orElseThrow(() -> new DocumentNotFound("Ricevimento merce", n));
            if (p.isReturn() || !PurchaseReceipt.COMPLETED.equals(p.status())) {
                throw new ValidationError("Il ricevimento " + n + " non si può fatturare");
            }
            if (supplier != null && !supplier.equals(p.supplier())) {
                throw new ValidationError("I ricevimenti sono di fornitori diversi: una fattura è di un solo fornitore");
            }
            supplier = p.supplier();
            for (PurchaseReceipt.Item i : p.items()) {
                double netQty = i.qty() - i.returnedQty();
                double left = Money.eur(netQty * i.rate() - i.billedAmt());
                if (netQty <= 0 || left <= 0.005) continue;
                double qty = i.rate() > 0 ? Money.qty(left / i.rate()) : netQty;
                rows.add(new PurchaseInvoice.Row(i.itemCode(), i.itemName(), qty, i.uom(), i.rate(), i.vatRate(), null,
                        i.purchaseOrderItem(), i.name()));
            }
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Questi ricevimenti sono già stati fatturati");
        }
        return new PurchaseInvoice.Form(supplier, null, null, today(), null, null, rows);
    }

    /** Fattura dall'ordine (merce pagata in anticipo, servizi): quello che resta da fatturare dell'ordinato. */
    public PurchaseInvoice.Form fromOrder(String name) {
        PurchaseOrder o = orders.find(name).orElseThrow(() -> new DocumentNotFound("Ordine al fornitore", name));
        if (o.draft() || PurchaseOrder.CANCELLED.equals(o.status())) {
            throw new ValidationError("Si fattura solo un ordine confermato");
        }
        List<PurchaseInvoice.Row> rows = new ArrayList<>();
        for (PurchaseOrder.Item i : o.items()) {
            double left = Money.eur(i.amount() - i.billedAmt());
            if (left <= 0.005) continue;
            double rate = i.netRate();
            double qty = rate > 0 ? Money.qty(left / rate) : i.qty();
            rows.add(new PurchaseInvoice.Row(i.itemCode(), i.itemName(), qty, i.uom(), rate, i.vatRate(), null,
                    i.name(), null));
        }
        if (rows.isEmpty()) {
            throw new ValidationError("L'ordine " + name + " è già stato fatturato");
        }
        return new PurchaseInvoice.Form(o.supplier(), null, null, today(), null, null, rows);
    }

    // =====================================================================
    // bozza
    // =====================================================================

    @Transactional
    public PurchaseInvoice create(PurchaseInvoice.Form form, String owner) {
        Validated v = validate(form, null);
        String name = naming.next(NAMING_SERIES, v.posting());
        repository.insert(name, form, v.supplier().name(), v.posting(), v.due(), owner);
        repository.replaceItems(name, v.items());
        return get(name);
    }

    @Transactional
    public PurchaseInvoice update(String name, PurchaseInvoice.Form form) {
        PurchaseInvoice current = get(name);
        requireDraft(current);
        Validated v = validate(form, name);
        if (v.posting().getYear() != current.postingDate().getYear()) {
            throw new ValidationError("La data di registrazione deve restare nell'anno "
                    + current.postingDate().getYear() + " della numerazione");
        }
        repository.updateHeader(name, form, v.supplier().name(), v.posting(), v.due());
        repository.replaceItems(name, v.items());
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        PurchaseInvoice p = get(name);
        if (!p.draft()) {
            throw new ValidationError("Si elimina solo una fattura in bozza; una registrata si annulla");
        }
        repository.delete(name);
    }

    private record Validated(Supplier supplier, LocalDate posting, LocalDate due, List<PurchaseInvoice.Item> items) {
    }

    private Validated validate(PurchaseInvoice.Form f, String self) {
        Supplier supplier = suppliers.requireActive(f.supplier());
        if (blank(f.billNo())) {
            throw new ValidationError("Indica il numero della fattura del fornitore");
        }
        if (f.billNo().strip().length() > 140) {
            throw new ValidationError("Il numero della fattura è troppo lungo");
        }
        if (f.billDate() == null) {
            throw new ValidationError("Indica la data della fattura del fornitore");
        }
        if (f.billDate().isAfter(today())) {
            throw new ValidationError("La data della fattura non può essere nel futuro");
        }
        LocalDate posting = f.postingDate() == null ? today() : f.postingDate();
        if (posting.isBefore(f.billDate())) {
            throw new ValidationError("La data di registrazione non può precedere la data del documento");
        }
        LocalDate due = f.dueDate() == null ? suppliers.dueDate(supplier, f.billDate()) : f.dueDate();
        if (due.isBefore(f.billDate())) {
            throw new ValidationError("La scadenza non può essere prima della data della fattura");
        }
        repository.duplicate(supplier.name(), f.billNo().strip(), f.billDate().getYear(), self).ifPresent(other -> {
            throw new ValidationError("La fattura " + f.billNo().strip() + " di " + supplier.supplierName()
                    + " del " + f.billDate().getYear() + " è già registrata (" + other + ")");
        });
        if (f.items() == null || f.items().isEmpty()) {
            throw new ValidationError("Aggiungi almeno una riga");
        }
        double defaultVat = settings.get().defaultVatRate();
        List<PurchaseInvoice.Item> rows = new ArrayList<>();
        int idx = 0;
        for (PurchaseInvoice.Row r : f.items()) {
            if (r == null || (blank(r.itemCode()) && blank(r.description()) && r.rate() == null)) continue;
            idx++;
            String where = "Riga " + idx + ": ";
            PurchaseReceipt.Item ri = null;
            String receipt = null;
            if (r.purchaseReceiptItem() != null) {
                ri = receipts.item(r.purchaseReceiptItem())
                        .orElseThrow(() -> new ValidationError(where + "la riga del ricevimento non esiste più"));
                receipt = receipts.parentOf(ri.name()).orElseThrow();
                PurchaseReceipt p = receipts.find(receipt).orElseThrow();
                if (p.isReturn() || !PurchaseReceipt.COMPLETED.equals(p.status())) {
                    throw new ValidationError(where + "il ricevimento " + receipt + " non si può fatturare");
                }
                if (!p.supplier().equals(supplier.name())) {
                    throw new ValidationError(where + "il ricevimento " + receipt + " è di un altro fornitore");
                }
            }
            PurchaseOrder.Item oi = null;
            String order = null;
            if (r.purchaseOrderItem() != null) {
                oi = orders.item(r.purchaseOrderItem()).orElse(null);
                if (oi != null) {
                    order = orders.parentOf(oi.name()).orElseThrow();
                    PurchaseOrder o = orders.find(order).orElseThrow();
                    if (o.draft() || PurchaseOrder.CANCELLED.equals(o.status())) {
                        throw new ValidationError(where + "l'ordine " + order + " non è confermato");
                    }
                    if (!o.supplier().equals(supplier.name())) {
                        throw new ValidationError(where + "l'ordine " + order + " è di un altro fornitore");
                    }
                }
            }
            String code = blankToNull(r.itemCode());
            if (code == null && ri != null) code = ri.itemCode();
            if (code == null && oi != null) code = oi.itemCode();
            Item item = null;
            if (code != null) {
                String c = code;
                item = items.find(code).orElseThrow(() -> new ValidationError(where + "l'articolo " + c + " non esiste"));
            }
            String description = blankToNull(r.description());
            if (description == null && item != null) description = item.itemName();
            if (description == null) {
                throw new ValidationError(where + "scrivi la descrizione (es. Spese di trasporto)");
            }
            if (description.length() > 500) {
                throw new ValidationError(where + "la descrizione è troppo lunga");
            }
            double qty = r.qty() == null ? 1 : r.qty();
            if (qty <= 0) {
                throw new ValidationError(where + "la quantità deve essere maggiore di zero");
            }
            Double rate = r.rate();
            if (rate == null && ri != null) rate = ri.rate();
            if (rate == null && oi != null) rate = oi.netRate();
            if (rate == null) {
                throw new ValidationError(where + "indica il prezzo");
            }
            double vat = r.vatRate() != null ? r.vatRate()
                    : ri != null ? ri.vatRate() : oi != null ? oi.vatRate() : defaultVat;
            if (vat < 0 || vat >= 100) {
                throw new ValidationError(where + "l'aliquota IVA va da 0 a 99 %");
            }
            String nature = blankToNull(r.vatNature());
            if (vat == 0) {
                if (nature == null) {
                    throw new ValidationError(where + "per le righe con aliquota 0 % indica la natura IVA");
                }
                String n = nature;
                if (PurchaseInvoice.VAT_NATURES.stream().noneMatch(x -> x[0].equals(n))) {
                    throw new ValidationError(where + "natura IVA non valida: " + nature);
                }
            } else {
                nature = null;
            }
            String uom = blankToNull(r.uom());
            if (uom == null && ri != null) uom = ri.uom();
            if (uom == null && oi != null) uom = oi.uom();
            if (uom == null && item != null) uom = item.stockUom();
            rows.add(new PurchaseInvoice.Item(null, idx, code, description, qty, uom, Money.rate(rate),
                    Money.eur(qty * rate), vat, nature, order != null ? order : ri == null ? null : ri.purchaseOrder(),
                    oi != null ? oi.name() : ri == null ? null : ri.purchaseOrderItem(), receipt,
                    ri == null ? null : ri.name(), null));
        }
        if (rows.isEmpty()) {
            throw new ValidationError("Aggiungi almeno una riga");
        }
        return new Validated(supplier, posting, due, rows);
    }

    // =====================================================================
    // registrazione, annullamento, pagamenti
    // =====================================================================

    /** Registrazione: il residuo è il totale, ordini e ricevimenti risultano fatturati. */
    @Transactional
    public PurchaseInvoice submit(String name, String user) {
        PurchaseInvoice p = get(name);
        requireDraft(p);
        repository.duplicate(p.supplier(), p.billNo(), p.billDate().getYear(), name).ifPresent(other -> {
            throw new ValidationError("La fattura " + p.billNo() + " di " + p.supplierName() + " è già registrata ("
                    + other + ")");
        });
        if (p.grandTotal() <= 0) {
            throw new ValidationError("Il totale della fattura deve essere positivo");
        }
        repository.submit(name, user);
        updateBilled(p, 1);
        return get(name);
    }

    /** Annullamento (solo titolare): solo senza pagamenti. */
    @Transactional
    public PurchaseInvoice cancel(String name) {
        PurchaseInvoice p = get(name);
        if (p.draft()) {
            throw new ValidationError("La fattura è in bozza: si può eliminare");
        }
        if (PurchaseInvoice.CANCELLED.equals(p.status())) {
            throw new ValidationError("La fattura " + name + " è già annullata");
        }
        if (!p.payments().isEmpty()) {
            throw new ValidationError("Alla fattura sono collegati dei pagamenti: eliminali prima");
        }
        repository.cancel(name);
        updateBilled(p, -1);
        return get(name);
    }

    private void updateBilled(PurchaseInvoice p, int sign) {
        Set<String> touchedOrders = new LinkedHashSet<>();
        Set<String> touchedReceipts = new LinkedHashSet<>();
        for (PurchaseInvoice.Item i : p.items()) {
            if (i.purchaseOrderItem() != null && orders.item(i.purchaseOrderItem()).isPresent()) {
                orders.addBilled(i.purchaseOrderItem(), sign * i.amount());
                orders.parentOf(i.purchaseOrderItem()).ifPresent(touchedOrders::add);
            }
            if (i.purchaseReceiptItem() != null && receipts.item(i.purchaseReceiptItem()).isPresent()) {
                receipts.addBilled(i.purchaseReceiptItem(), sign * i.amount());
                receipts.parentOf(i.purchaseReceiptItem()).ifPresent(touchedReceipts::add);
            }
        }
        touchedOrders.forEach(orders::refreshPercentages);
        touchedReceipts.forEach(receipts::refreshPerBilled);
    }

    /** Pagamento: senza importo si salda tutto il residuo; mai oltre il residuo. */
    @Transactional
    public PurchaseInvoice addPayment(String name, PurchaseInvoice.PaymentForm f, String user) {
        PurchaseInvoice p = get(name);
        if (!PurchaseInvoice.SUBMITTED.equals(p.status())) {
            throw new ValidationError("Si paga solo una fattura registrata");
        }
        if (p.outstandingAmount() <= 0.005) {
            throw new ValidationError("La fattura " + p.billNo() + " è già pagata");
        }
        double amount = f.amount() == null ? p.outstandingAmount() : Money.eur(f.amount());
        if (amount <= 0) {
            throw new ValidationError("L'importo del pagamento deve essere maggiore di zero");
        }
        if (amount > p.outstandingAmount() + 0.005) {
            throw new ValidationError("Importo superiore al residuo da pagare (" + String.format(java.util.Locale.ITALY,
                    "%,.2f", p.outstandingAmount()) + " €)");
        }
        LocalDate date = f.paymentDate() == null ? today() : f.paymentDate();
        if (date.isAfter(today())) {
            throw new ValidationError("Il pagamento non può avere una data futura");
        }
        String mode = blank(f.modeOfPayment()) ? "Bonifico" : f.modeOfPayment().strip();
        if (!PurchaseInvoice.PAYMENT_MODES.contains(mode)) {
            throw new ValidationError("Modalità di pagamento non valida: " + mode);
        }
        repository.insertPayment(naming.next(PAYMENT_SERIES, date), name, p.supplier(), f, date, amount, mode, user);
        repository.refreshOutstanding(name);
        return get(name);
    }

    /** Eliminazione di un pagamento registrato per errore (solo titolare). */
    @Transactional
    public PurchaseInvoice deletePayment(String payment) {
        String invoice = repository.invoiceOfPayment(payment)
                .orElseThrow(() -> new DocumentNotFound("Pagamento", payment));
        repository.deletePayment(payment);
        repository.refreshOutstanding(invoice);
        return get(invoice);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static void requireDraft(PurchaseInvoice p) {
        if (!p.draft()) {
            throw new ValidationError("La fattura " + p.name() + " non è più in bozza");
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String blankToNull(String s) {
        return blank(s) ? null : s.strip();
    }
}
