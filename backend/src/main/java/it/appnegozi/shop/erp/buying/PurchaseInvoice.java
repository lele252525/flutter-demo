/*
 * Ispirato a ERPNext (erpnext/accounts/doctype/purchase_invoice/purchase_invoice.json,
 * purchase_invoice_item.json; payment_entry per i pagamenti).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: castelletto IVA con aliquota o natura, controllo dei duplicati e pagamenti con
 * residuo come nell'MVP "SGA"; senza scritture contabili.
 */
package it.appnegozi.shop.erp.buying;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Fattura ricevuta da un fornitore, con i suoi pagamenti. */
public record PurchaseInvoice(
        String name,
        String supplier,
        String supplierName,
        String billNo,
        LocalDate billDate,
        LocalDate postingDate,
        LocalDate dueDate,
        String status,
        /** da pagare, in parte, pagata, scaduta, annullata, bozza */
        String paymentStatus,
        double netTotal,
        double totalTaxes,
        double grandTotal,
        double outstandingAmount,
        String remarks,
        String owner,
        OffsetDateTime submittedOn,
        String submittedBy,
        List<Item> items,
        List<VatLine> vat,
        List<Payment> payments) {

    public static final String DRAFT = "Draft";
    public static final String SUBMITTED = "Submitted";
    public static final String CANCELLED = "Cancelled";

    /** Stato del pagamento, calcolato dal residuo e dalla scadenza. */
    public static final String UNPAID = "Unpaid";
    public static final String PARTLY_PAID = "Partly Paid";
    public static final String PAID = "Paid";
    public static final String OVERDUE = "Overdue";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    public static String paymentStatus(String status, double grandTotal, double outstanding, LocalDate due,
                                       LocalDate today) {
        if (!SUBMITTED.equals(status)) {
            return status;
        }
        if (outstanding <= 0.005) return PAID;
        if (due.isBefore(today)) return OVERDUE;
        return outstanding < grandTotal - 0.005 ? PARTLY_PAID : UNPAID;
    }

    /** Riga: un articolo (anche da ordine o ricevimento) o una spesa senza articolo. */
    public record Item(UUID name, int idx, String itemCode, String description, double qty, String uom, double rate,
                       double amount, double vatRate, String vatNature, String purchaseOrder, UUID purchaseOrderItem,
                       String purchaseReceipt, UUID purchaseReceiptItem,
                       /** prezzo per unità del ricevimento o dell'ordine collegato, per vedere le differenze */
                       Double expectedRate) {
    }

    /** Riga del castelletto IVA. */
    public record VatLine(double vatRate, String vatNature, double taxable, double tax) {
    }

    public record Payment(String name, LocalDate paymentDate, double amount, String modeOfPayment, String reference,
                          String remarks, String owner) {
    }

    /** Il modulo. Senza scadenza la si calcola dai termini di pagamento del fornitore. */
    public record Form(String supplier, String billNo, LocalDate billDate, LocalDate postingDate, LocalDate dueDate,
                       String remarks, List<Row> items) {
    }

    public record Row(String itemCode, String description, Double qty, String uom, Double rate, Double vatRate,
                      String vatNature, UUID purchaseOrderItem, UUID purchaseReceiptItem) {
    }

    public record PaymentForm(LocalDate paymentDate, Double amount, String modeOfPayment, String reference,
                              String remarks) {
    }

    public record Summary(String name, String supplier, String supplierName, String billNo, LocalDate billDate,
                          LocalDate dueDate, String status, String paymentStatus, double netTotal, double totalTaxes,
                          double grandTotal, double outstandingAmount) {
    }

    /** Nature IVA della fattura elettronica per le righe senza imposta. */
    public static final List<String[]> VAT_NATURES = List.of(
            new String[]{"N1", "Escluse ex art. 15"},
            new String[]{"N2.1", "Non soggette (artt. da 7 a 7-septies)"},
            new String[]{"N2.2", "Non soggette, altri casi"},
            new String[]{"N3.1", "Non imponibili, esportazioni"},
            new String[]{"N3.2", "Non imponibili, cessioni intracomunitarie"},
            new String[]{"N3.5", "Non imponibili, dichiarazioni d'intento"},
            new String[]{"N3.6", "Non imponibili, altre operazioni"},
            new String[]{"N4", "Esenti"},
            new String[]{"N5", "Regime del margine"},
            new String[]{"N6.1", "Inversione contabile (reverse charge)"},
            new String[]{"N7", "IVA assolta in altro stato UE"});

    public static final List<String> PAYMENT_MODES = List.of("Bonifico", "Contanti", "Carta", "Assegno", "RiBa", "Altro");
}
