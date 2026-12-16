/*
 * Struttura ispirata a ERPNext (erpnext/manufacturing/doctype/bom, bom_item, bom_operation).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: versioni con stato, viste, alternative, accessori, parametri e vincoli come
 * nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.manufacturing;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Distinta base di un articolo, in una versione. Si modifica solo in bozza; rilasciata è
 * quella in uso (una per articolo); obsoleta resta nello storico.
 */
public record Bom(
        String name,
        String item,
        String itemName,
        String stockUom,
        int version,
        String description,
        String remarks,
        /** lotto standard: su questa quantità si spalma l'attrezzaggio nel costo standard */
        double quantity,
        String status,
        OffsetDateTime releasedOn,
        String releasedBy,
        String owner,
        List<Row> items,
        List<Operation> operations,
        List<Parameter> parameters,
        List<Constraint> constraints) {

    public static final String DRAFT = "Draft";
    public static final String RELEASED = "Released";
    public static final String OBSOLETE = "Obsolete";

    /** Vista della riga: in tutte, solo tecnica (progettazione) o solo di produzione. */
    public static final String VIEW_ALL = "All";
    public static final String VIEW_TECHNICAL = "Technical";
    public static final String VIEW_PRODUCTION = "Production";
    public static final List<String> VIEWS = List.of(VIEW_ALL, VIEW_TECHNICAL, VIEW_PRODUCTION);

    public static final String REQUIRES = "Requires";
    public static final String EXCLUDES = "Excludes";

    public boolean draft() {
        return DRAFT.equals(status);
    }

    public boolean released() {
        return RELEASED.equals(status);
    }

    /** Ha qualcosa da scegliere: alternative, accessori o parametri. */
    public boolean configurable() {
        return !parameters.isEmpty() || items.stream().anyMatch(Row::conditioned);
    }

    /** Le due viste si sovrappongono se una delle due vale per tutte o sono uguali. */
    public static boolean viewsOverlap(String a, String b) {
        return VIEW_ALL.equals(a) || VIEW_ALL.equals(b) || a.equals(b);
    }

    /**
     * Componente (BOM Item). {@code qty} è per 1 unità del padre nell'unità {@code uom}
     * (vuota = unità di magazzino del componente); {@code conversionFactor} la porta
     * all'unità di magazzino.
     */
    public record Row(
            UUID name,
            int idx,
            String itemCode,
            String itemName,
            String stockUom,
            double qty,
            String uom,
            double conversionFactor,
            double scrapPct,
            String bomView,
            String variantGroup,
            boolean isOptional,
            boolean isDefault,
            String parameter,
            String remarks) {

        /** Alternativa di un gruppo o accessorio facoltativo: dipende dalle scelte. */
        public boolean conditioned() {
            return variantGroup != null || isOptional;
        }

        /** Quantità nell'unità di magazzino del componente, per 1 del padre. */
        public double baseQty() {
            return Calc.round(qty * conversionFactor, 4);
        }

        /** Con lo scarto: quantità da prelevare per 1 del padre. */
        public double effectiveQty() {
            double scrap = Calc.round(scrapPct / 100.0, 6);
            return Calc.round(qty * conversionFactor * (1 + scrap), 4);
        }

        /** Con lo scarto e il valore del parametro (se la riga ne ha uno). */
        public double effectiveQty(double parameterValue) {
            return parameter == null ? effectiveQty() : Calc.round(effectiveQty() * parameterValue, 4);
        }
    }

    /** Fase del ciclo di lavoro (BOM Operation): minuti di attrezzaggio per lotto e per pezzo. */
    public record Operation(
            UUID name,
            int idx,
            String workstation,
            String workstationName,
            String description,
            double setupTime,
            double timePerUnit,
            String tools,
            String remarks) {
    }

    /** Parametro del configuratore (es. L, lunghezza in metri). */
    public record Parameter(String code, String description, String uom, Double minValue, Double maxValue,
                            Double defaultValue) {
    }

    /** Vincolo: se c'è {@code ifItem} allora serve (Requires) o è vietato (Excludes) {@code thenItem}. */
    public record Constraint(String constraintType, String ifItem, String thenItem, String remarks) {
    }

    // ---------- moduli ----------

    /** Testata e contenuto, come arrivano dal web o dall'app. Liste {@code null}: restano come sono. */
    public record Form(
            String item,
            String description,
            String remarks,
            Double quantity,
            List<RowForm> items,
            List<OperationForm> operations,
            List<Parameter> parameters,
            List<Constraint> constraints) {
    }

    public record RowForm(
            Integer idx,
            String itemCode,
            Double qty,
            String uom,
            Double scrapPct,
            String bomView,
            String variantGroup,
            Boolean isOptional,
            Boolean isDefault,
            String parameter,
            String remarks) {

        /** Riga semplice: componente e quantità. */
        public RowForm(String itemCode, double qty) {
            this(null, itemCode, qty, null, null, null, null, null, null, null, null);
        }
    }

    public record OperationForm(String workstation, String description, Double setupTime, Double timePerUnit,
                                String tools, String remarks) {
    }

    /** Elenco: una riga per versione. */
    public record Summary(String name, String item, String itemName, String itemGroup, String category,
                          String macroCategory, int version, String description, String status, double quantity,
                          int components, int operations, boolean planning, boolean configurable) {
    }
}
