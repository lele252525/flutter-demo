/*
 * Ispirato a ERPNext (erpnext/selling/doctype/sales_order/sales_order.json, sales_order_item.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: evasione ricalcolata da DDT e fatture e chiusura a saldo come nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.selling;

import com.fasterxml.jackson.annotation.JsonProperty;
import it.appnegozi.shop.erp.buying.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Ordine di un cliente. */
public record SalesOrder(String name, String customer, String customerName, LocalDate transactionDate,
                         LocalDate deliveryDate, String setWarehouse, String customerPo, String quotation,
                         String status, double totalQty, double netTotal, double totalTaxes, double grandTotal,
                         double perDelivered, double perBilled, String remarks, String owner, List<Item> items) {

    public static final String DRAFT = "Draft";
    public static final String TO_DELIVER_AND_BILL = "To Deliver and Bill";
    public static final String TO_DELIVER = "To Deliver";
    public static final String TO_BILL = "To Bill";
    public static final String COMPLETED = "Completed";
    public static final String CLOSED = "Closed";
    public static final String CANCELLED = "Cancelled";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    /** Confermato e non chiuso: si può ancora consegnare o fatturare. */
    public boolean open() {
        return TO_DELIVER_AND_BILL.equals(status) || TO_DELIVER.equals(status) || TO_BILL.equals(status);
    }

    public boolean toDeliver() {
        return TO_DELIVER_AND_BILL.equals(status) || TO_DELIVER.equals(status);
    }

    public boolean toBill() {
        return TO_DELIVER_AND_BILL.equals(status) || TO_BILL.equals(status);
    }

    public record Item(UUID name, int idx, String itemCode, String itemName, double qty, String uom, String stockUom,
                       double conversionFactor, double stockQty, double rate, double discountPct, double amount,
                       double vatRate, String vatNature, LocalDate deliveryDate, String warehouse,
                       double deliveredQty, double billedQty, double actualQty, String remarks) {

        /** Ancora da consegnare, nell'unità della riga. */
        @JsonProperty("pending_qty")
        public double pendingQty() {
            return Math.max(Money.qty(qty - deliveredQty), 0);
        }

        /** Consegnato e non ancora fatturato, nell'unità della riga. */
        @JsonProperty("to_bill_qty")
        public double toBillQty() {
            return Math.max(Money.qty(qty - billedQty), 0);
        }

        @JsonProperty("net_rate")
        public double netRate() {
            return Money.rate(rate * (1 - discountPct / 100));
        }
    }

    public record Form(String customer, LocalDate transactionDate, LocalDate deliveryDate, String setWarehouse,
                       String customerPo, String remarks, List<SalesLines.Row> items) {
    }

    public record Summary(String name, String customer, String customerName, LocalDate transactionDate,
                          LocalDate deliveryDate, String status, double grandTotal, double perDelivered,
                          double perBilled, boolean late) {
    }
}
