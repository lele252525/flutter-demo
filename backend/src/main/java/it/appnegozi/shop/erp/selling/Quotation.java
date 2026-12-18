/*
 * Ispirato a ERPNext (erpnext/selling/doctype/quotation/quotation.json, quotation_item.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: stati e passaggi dell'offerta dell'MVP "SGA" (bozza, inviata, accettata, rifiutata).
 */
package it.appnegozi.shop.erp.selling;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Offerta (preventivo) a un cliente. */
public record Quotation(String name, String customer, String customerName, LocalDate transactionDate,
                        LocalDate validTill, String status, String lostReason, double totalQty, double netTotal,
                        double totalTaxes, double grandTotal, String remarks, String owner, String salesOrder,
                        List<Item> items) {

    public static final String DRAFT = "Draft";
    public static final String OPEN = "Open";
    public static final String ORDERED = "Ordered";
    public static final String LOST = "Lost";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    /** Inviata e oltre la data di validità. */
    public boolean expiredOn(LocalDate today) {
        return OPEN.equals(status) && validTill.isBefore(today);
    }

    public record Item(UUID name, int idx, String itemCode, String itemName, double qty, String uom, String stockUom,
                       double conversionFactor, double stockQty, double rate, double discountPct, double amount,
                       double vatRate, String vatNature, String remarks) {

        @JsonProperty("net_rate")
        public double netRate() {
            return it.appnegozi.shop.erp.buying.Money.rate(rate * (1 - discountPct / 100));
        }
    }

    public record Form(String customer, LocalDate transactionDate, LocalDate validTill, String remarks,
                       List<SalesLines.Row> items) {
    }

    public record Summary(String name, String customer, String customerName, LocalDate transactionDate,
                          LocalDate validTill, String status, boolean expired, double netTotal, double grandTotal,
                          String salesOrder) {
    }
}
