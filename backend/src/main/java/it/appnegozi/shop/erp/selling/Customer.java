/*
 * Ispirato a ERPNext (erpnext/selling/doctype/customer/customer.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: dati per la fattura elettronica (codice destinatario, PEC, nome e cognome dei
 * privati) e condizioni di vendita come nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.selling;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
import java.util.Map;

/** Cliente. */
public record Customer(
        String name,
        String customerName,
        boolean individual,
        String firstName,
        String lastName,
        String country,
        String taxId,
        String fiscalCode,
        String addressLine,
        String pincode,
        String city,
        String province,
        String email,
        String phone,
        String pec,
        String sdiCode,
        String contactPerson,
        int paymentDays,
        boolean paymentEndOfMonth,
        String paymentMode,
        double discountPct,
        String priceList,
        Double creditLimit,
        String notes,
        boolean disabled) {

    /** Modalità di pagamento della fattura elettronica (le più usate). */
    public static final Map<String, String> PAYMENT_MODES = new LinkedHashMap<>();

    static {
        PAYMENT_MODES.put("MP01", "Contanti");
        PAYMENT_MODES.put("MP02", "Assegno");
        PAYMENT_MODES.put("MP05", "Bonifico");
        PAYMENT_MODES.put("MP08", "Carta di pagamento");
        PAYMENT_MODES.put("MP12", "RiBa");
        PAYMENT_MODES.put("MP19", "Addebito diretto SEPA");
    }

    /** "30 gg data fattura fine mese", "Rimessa diretta". */
    @JsonProperty("payment_terms")
    public String paymentTerms() {
        if (paymentDays == 0) {
            return paymentEndOfMonth ? "Fine mese" : "Rimessa diretta";
        }
        return paymentDays + " gg data fattura" + (paymentEndOfMonth ? " fine mese" : "");
    }

    /** CAP, città e provincia su una riga. */
    @JsonProperty("place")
    public String place() {
        StringBuilder b = new StringBuilder();
        if (pincode != null) b.append(pincode).append(' ');
        if (city != null) b.append(city);
        if (province != null) b.append(" (").append(province).append(')');
        return b.toString().strip();
    }

    public record Form(String name, String customerName, Boolean individual, String firstName, String lastName,
                       String country, String taxId, String fiscalCode, String addressLine, String pincode,
                       String city, String province, String email, String phone, String pec, String sdiCode,
                       String contactPerson, Integer paymentDays, Boolean paymentEndOfMonth, String paymentMode,
                       Double discountPct, String priceList, Double creditLimit, String notes, Boolean disabled) {
    }

    /** Riga dell'elenco: ordini da consegnare, DDT da fatturare e, solo per il titolare, crediti. */
    public record Summary(String name, String customerName, String taxId, String city, String phone, String email,
                          boolean disabled, int openOrders, int toBill, double outstanding, double overdue) {
    }
}
