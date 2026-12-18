/*
 * Ispirato a ERPNext (erpnext/buying/doctype/supplier/supplier.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: dati fiscali italiani e controlli dell'MVP "SGA"; termini di pagamento in giorni.
 */
package it.appnegozi.shop.erp.buying;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Fornitore: chi ci vende la merce. */
public record Supplier(
        String name,
        String supplierName,
        boolean individual,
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
        String iban,
        String contactPerson,
        int paymentDays,
        boolean paymentEndOfMonth,
        int leadTimeDays,
        String notes,
        boolean disabled) {

    /** "30 gg DF FM", "Rimessa diretta". */
    @JsonProperty("payment_terms")
    public String paymentTerms() {
        if (paymentDays == 0) {
            return paymentEndOfMonth ? "Fine mese" : "Rimessa diretta";
        }
        return paymentDays + " gg data fattura" + (paymentEndOfMonth ? " fine mese" : "");
    }

    /** Il modulo (nuovo o modifica). {@code name} vuoto: il codice si genera da solo. */
    public record Form(String name, String supplierName, Boolean individual, String country, String taxId,
                       String fiscalCode, String addressLine, String pincode, String city, String province,
                       String email, String phone, String pec, String iban, String contactPerson, Integer paymentDays,
                       Boolean paymentEndOfMonth, Integer leadTimeDays, String notes, Boolean disabled) {
    }

    /** Riga dell'elenco, con ordini aperti e debito residuo. */
    public record Summary(String name, String supplierName, String taxId, String city, String phone, String email,
                          boolean disabled, int openOrders, double outstanding, double overdue) {
    }
}
