package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.manufacturing.Bom;

import java.util.ArrayList;
import java.util.List;

/**
 * Modulo web della distinta base: testata, componenti, fasi, parametri e vincoli
 * ({@code rows[0].itemCode}, {@code operations[0].workstation}, ...).
 * È il "form backing bean" alla Spring MVC: getter e setter, poi {@link #toForm()}.
 */
public class BomWebForm {

    /** Tipo di riga nella tendina: sempre, facoltativa, alternativa di un gruppo. */
    public static final String ALWAYS = "";
    public static final String OPTIONAL = "facoltativa";
    public static final String ALTERNATIVE = "alternativa";
    public static final String DEFAULT_ALTERNATIVE = "predefinita";

    private String item;
    private String description;
    private String remarks;
    private Double quantity = 1.0;
    private List<Row> rows = new ArrayList<>();
    private List<Operation> operations = new ArrayList<>();
    private List<Parameter> parameters = new ArrayList<>();
    private List<Constraint> constraints = new ArrayList<>();

    public static class Row {
        private String itemCode;
        private Double qty;
        private String uom;
        private Double scrapPct;
        private String bomView = Bom.VIEW_ALL;
        private String kind = ALWAYS;
        private String variantGroup;
        private String parameter;
        private String remarks;

        boolean isBlank() {
            return (itemCode == null || itemCode.isBlank()) && qty == null;
        }

        public String getItemCode() { return itemCode; }
        public void setItemCode(String itemCode) { this.itemCode = itemCode; }
        public Double getQty() { return qty; }
        public void setQty(Double qty) { this.qty = qty; }
        public String getUom() { return uom; }
        public void setUom(String uom) { this.uom = uom; }
        public Double getScrapPct() { return scrapPct; }
        public void setScrapPct(Double scrapPct) { this.scrapPct = scrapPct; }
        public String getBomView() { return bomView; }
        public void setBomView(String bomView) { this.bomView = bomView; }
        public String getKind() { return kind; }
        public void setKind(String kind) { this.kind = kind; }
        public String getVariantGroup() { return variantGroup; }
        public void setVariantGroup(String variantGroup) { this.variantGroup = variantGroup; }
        public String getParameter() { return parameter; }
        public void setParameter(String parameter) { this.parameter = parameter; }
        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }
    }

    public static class Operation {
        private String workstation;
        private String description;
        private Double setupTime;
        private Double timePerUnit;
        private String tools;

        boolean isBlank() {
            return (workstation == null || workstation.isBlank()) && setupTime == null && timePerUnit == null;
        }

        public String getWorkstation() { return workstation; }
        public void setWorkstation(String workstation) { this.workstation = workstation; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public Double getSetupTime() { return setupTime; }
        public void setSetupTime(Double setupTime) { this.setupTime = setupTime; }
        public Double getTimePerUnit() { return timePerUnit; }
        public void setTimePerUnit(Double timePerUnit) { this.timePerUnit = timePerUnit; }
        public String getTools() { return tools; }
        public void setTools(String tools) { this.tools = tools; }
    }

    public static class Parameter {
        private String code;
        private String description;
        private String uom;
        private Double minValue;
        private Double maxValue;
        private Double defaultValue;

        boolean isBlank() {
            return code == null || code.isBlank();
        }

        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getUom() { return uom; }
        public void setUom(String uom) { this.uom = uom; }
        public Double getMinValue() { return minValue; }
        public void setMinValue(Double minValue) { this.minValue = minValue; }
        public Double getMaxValue() { return maxValue; }
        public void setMaxValue(Double maxValue) { this.maxValue = maxValue; }
        public Double getDefaultValue() { return defaultValue; }
        public void setDefaultValue(Double defaultValue) { this.defaultValue = defaultValue; }
    }

    public static class Constraint {
        private String constraintType = Bom.REQUIRES;
        private String ifItem;
        private String thenItem;
        private String remarks;

        boolean isBlank() {
            return (ifItem == null || ifItem.isBlank()) && (thenItem == null || thenItem.isBlank());
        }

        public String getConstraintType() { return constraintType; }
        public void setConstraintType(String constraintType) { this.constraintType = constraintType; }
        public String getIfItem() { return ifItem; }
        public void setIfItem(String ifItem) { this.ifItem = ifItem; }
        public String getThenItem() { return thenItem; }
        public void setThenItem(String thenItem) { this.thenItem = thenItem; }
        public String getRemarks() { return remarks; }
        public void setRemarks(String remarks) { this.remarks = remarks; }
    }

    /** Righe vuote in fondo a ogni tabella, per scrivere senza JavaScript. */
    public BomWebForm withBlankRows() {
        while (rows.size() < 3 || !rows.getLast().isBlank()) rows.add(new Row());
        if (operations.isEmpty() || !operations.getLast().isBlank()) operations.add(new Operation());
        if (parameters.isEmpty() || !parameters.getLast().isBlank()) parameters.add(new Parameter());
        if (constraints.isEmpty() || !constraints.getLast().isBlank()) constraints.add(new Constraint());
        return this;
    }

    public Bom.Form toForm() {
        List<Bom.RowForm> r = rows.stream().filter(x -> !x.isBlank()).map(x -> {
            String group = switch (x.kind == null ? ALWAYS : x.kind) {
                case ALTERNATIVE, DEFAULT_ALTERNATIVE -> blank(x.variantGroup) == null ? "?" : x.variantGroup.strip();
                default -> null;
            };
            return new Bom.RowForm(null, blank(x.itemCode), x.qty, blank(x.uom), x.scrapPct, x.bomView, group,
                    OPTIONAL.equals(x.kind), DEFAULT_ALTERNATIVE.equals(x.kind), blank(x.parameter), blank(x.remarks));
        }).toList();
        List<Bom.OperationForm> o = operations.stream().filter(x -> !x.isBlank())
                .map(x -> new Bom.OperationForm(blank(x.workstation), blank(x.description), x.setupTime,
                        x.timePerUnit, blank(x.tools), null)).toList();
        List<Bom.Parameter> p = parameters.stream().filter(x -> !x.isBlank())
                .map(x -> new Bom.Parameter(x.code.strip().toUpperCase(), blank(x.description), blank(x.uom),
                        x.minValue, x.maxValue, x.defaultValue)).toList();
        List<Bom.Constraint> c = constraints.stream().filter(x -> !x.isBlank())
                .map(x -> new Bom.Constraint(x.constraintType, blank(x.ifItem), blank(x.thenItem), blank(x.remarks)))
                .toList();
        return new Bom.Form(blank(item), blank(description), blank(remarks), quantity, r, o, p, c);
    }

    public static BomWebForm of(Bom bom) {
        BomWebForm f = new BomWebForm();
        f.item = bom.item();
        f.description = bom.description();
        f.remarks = bom.remarks();
        f.quantity = bom.quantity();
        for (Bom.Row r : bom.items()) {
            Row row = new Row();
            row.itemCode = r.itemCode();
            row.qty = r.qty();
            row.uom = r.uom();
            row.scrapPct = r.scrapPct() == 0 ? null : r.scrapPct();
            row.bomView = r.bomView();
            row.kind = r.variantGroup() != null ? (r.isDefault() ? DEFAULT_ALTERNATIVE : ALTERNATIVE)
                    : r.isOptional() ? OPTIONAL : ALWAYS;
            row.variantGroup = r.variantGroup();
            row.parameter = r.parameter();
            row.remarks = r.remarks();
            f.rows.add(row);
        }
        for (Bom.Operation o : bom.operations()) {
            Operation op = new Operation();
            op.workstation = o.workstation();
            op.description = o.description();
            op.setupTime = o.setupTime();
            op.timePerUnit = o.timePerUnit();
            op.tools = o.tools();
            f.operations.add(op);
        }
        for (Bom.Parameter p : bom.parameters()) {
            Parameter par = new Parameter();
            par.code = p.code();
            par.description = p.description();
            par.uom = p.uom();
            par.minValue = p.minValue();
            par.maxValue = p.maxValue();
            par.defaultValue = p.defaultValue();
            f.parameters.add(par);
        }
        for (Bom.Constraint c : bom.constraints()) {
            Constraint con = new Constraint();
            con.constraintType = c.constraintType();
            con.ifItem = c.ifItem();
            con.thenItem = c.thenItem();
            con.remarks = c.remarks();
            f.constraints.add(con);
        }
        return f;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    public String getItem() { return item; }
    public void setItem(String item) { this.item = item; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public Double getQuantity() { return quantity; }
    public void setQuantity(Double quantity) { this.quantity = quantity; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> rows) { this.rows = rows; }
    public List<Operation> getOperations() { return operations; }
    public void setOperations(List<Operation> operations) { this.operations = operations; }
    public List<Parameter> getParameters() { return parameters; }
    public void setParameters(List<Parameter> parameters) { this.parameters = parameters; }
    public List<Constraint> getConstraints() { return constraints; }
    public void setConstraints(List<Constraint> constraints) { this.constraints = constraints; }
}
