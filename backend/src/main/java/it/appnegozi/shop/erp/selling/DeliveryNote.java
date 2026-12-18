/*
 * Ispirato a ERPNext (erpnext/stock/doctype/delivery_note/delivery_note.json, delivery_note_item.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: dati del documento di trasporto italiano (DPR 472/96) come nell'MVP "SGA": causale,
 * trasporto a cura di, vettore, porto, aspetto dei beni, colli, peso, inizio del trasporto.
 */
package it.appnegozi.shop.erp.selling;

import com.fasterxml.jackson.annotation.JsonProperty;
import it.appnegozi.shop.erp.buying.Money;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Documento di trasporto (DDT) o reso di un cliente. */
public record DeliveryNote(String name, String customer, String customerName, LocalDate postingDate,
                           String setWarehouse, String transportReason, String shipName, String shipAddress,
                           String shipPincode, String shipCity, String shipProvince, String shipCountry,
                           String transportBy, String carrier, String freightTerms, String goodsAppearance,
                           Integer packages, Double grossWeight, Double netWeight, OffsetDateTime transportStart,
                           boolean isReturn, String returnAgainst, String status, double totalQty, double netTotal,
                           double totalTaxes, double grandTotal, double totalCost, double perBilled,
                           String stockEntry, String remarks, String owner, List<Item> items) {

    public static final String DRAFT = "Draft";
    public static final String TO_BILL = "To Bill";
    public static final String COMPLETED = "Completed";
    public static final String CANCELLED = "Cancelled";

    /** Prefisso del nome provvisorio delle bozze: il numero vero arriva all'emissione. */
    public static final String DRAFT_PREFIX = "BOZZA-DDT-";

    public static final List<String> REASONS = List.of("Vendita", "Conto visione", "Conto lavorazione", "Riparazione",
            "Omaggio", "Reso", "Altro");
    /** Causali che portano a una fattura. */
    public static final Set<String> BILLABLE = Set.of("Vendita");
    public static final List<String> TRANSPORT_BY = List.of("Mittente", "Destinatario", "Vettore");

    public boolean draft() {
        return DRAFT.equals(status);
    }

    /** Ha già un numero (emesso almeno una volta). */
    @JsonProperty("numbered")
    public boolean numbered() {
        return !name.startsWith(DRAFT_PREFIX);
    }

    @JsonProperty("billable")
    public boolean billable() {
        return !isReturn && BILLABLE.contains(transportReason);
    }

    @JsonProperty("margin")
    public double margin() {
        return Money.eur(netTotal - totalCost);
    }

    public record Item(UUID name, int idx, String itemCode, String itemName, double qty, String uom, String stockUom,
                       double conversionFactor, double stockQty, double rate, double discountPct, double amount,
                       double vatRate, String vatNature, String warehouse, String salesOrder, UUID soDetail,
                       UUID returnOf, double returnedQty, double billedQty, String batchNo, String batchDetail,
                       String serialNo, double incomingRate, String remarks) {

        /** Ancora da fatturare, nell'unità della riga (al netto dei resi). */
        @JsonProperty("to_bill_qty")
        public double toBillQty() {
            return Math.max(Money.qty(qty - returnedQty - billedQty), 0);
        }

        /** Si può ancora rendere. */
        @JsonProperty("returnable_qty")
        public double returnableQty() {
            return Math.max(Money.qty(qty - returnedQty), 0);
        }
    }

    public record Form(String customer, LocalDate postingDate, String setWarehouse, String transportReason,
                       String shipName, String shipAddress, String shipPincode, String shipCity, String shipProvince,
                       String shipCountry, String transportBy, String carrier, String freightTerms,
                       String goodsAppearance, Integer packages, Double grossWeight, Double netWeight,
                       OffsetDateTime transportStart, String remarks, List<Row> items) {
    }

    /**
     * Riga del modulo. Con {@code soDetail} articolo, unità e prezzo sono quelli dell'ordine; con
     * {@code returnOf} (solo nei resi) quelli della riga del DDT reso.
     */
    public record Row(String itemCode, String barcode, Double qty, String uom, Double rate, Double discountPct,
                      Double vatRate, String vatNature, UUID soDetail, UUID returnOf, String batchNo, String serialNo,
                      String remarks) {
    }

    public record Summary(String name, String customer, String customerName, LocalDate postingDate,
                          String transportReason, boolean isReturn, String status, double grandTotal,
                          double perBilled, Integer packages, String orders) {
    }
}
