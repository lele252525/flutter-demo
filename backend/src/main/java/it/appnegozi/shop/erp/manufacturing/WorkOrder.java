/*
 * Ispirato a ERPNext (erpnext/manufacturing/doctype/work_order, work_order_item).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: stati bozza/confermato/stornato e conferma in un solo movimento come
 * nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.manufacturing;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Ordine di produzione. In bozza impegna i componenti; confermato ha prelevato i
 * materiali e caricato il prodotto finito (un movimento di produzione); stornato ha
 * annullato quel movimento.
 */
public record WorkOrder(
        String name,
        LocalDate postingDate,
        String productionItem,
        String itemName,
        String stockUom,
        String bom,
        int bomVersion,
        double qty,
        String warehouse,
        String status,
        double standardCost,
        double materialCost,
        double operatingCost,
        double unitCost,
        String stockEntry,
        String configuration,
        String configurationDescription,
        String remarks,
        OffsetDateTime completedOn,
        String completedBy,
        OffsetDateTime reversedOn,
        String reversedBy,
        String reversalReason,
        String owner,
        List<Item> items) {

    public static final String DRAFT = "Draft";
    public static final String COMPLETED = "Completed";
    public static final String REVERSED = "Reversed";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    /** Materiale: previsto dalla distinta, effettivo da consumare (scarti, sostituzioni). */
    public record Item(UUID name, int idx, UUID bomItem, String itemCode, String itemName, String stockUom,
                       double requiredQty, double consumedQty, String remarks) {
    }

    /** Nuovo ordine. {@code configuration}: forma compatta delle scelte (vuota = predefinite). */
    public record Form(String bom, Double qty, String warehouse, LocalDate postingDate, String remarks,
                       String configuration) {
    }

    /** Modifica della bozza. */
    public record Update(Double qty, String warehouse, LocalDate postingDate, String remarks, List<ItemUpdate> items) {
    }

    public record ItemUpdate(UUID name, Double consumedQty, String remarks) {
    }

    public record Summary(String name, LocalDate postingDate, String productionItem, String itemName, String stockUom,
                          String bom, int bomVersion, double qty, String warehouse, String status,
                          double standardCost, double unitCost, String configurationDescription) {
    }
}
