/*
 * Tradotto da ERPNext (erpnext/stock/doctype/warehouse/warehouse.py; erpnext/stock/utils.py:
 * validate_warehouse_company, is_group_warehouse, validate_disabled_warehouse).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; il nome è warehouse_name senza la sigla dell'azienda.
 */
package it.appnegozi.shop.erp.stock.warehouse;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NestedSet;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Magazzini del negozio, ad albero (es. Tutti i magazzini → Negozio, Retro, Deposito). */
@Service
public class WarehouseService {

    public record Warehouse(String name, String warehouseName, String parentWarehouse, boolean isGroup,
                            boolean disabled, int lft, int rgt) {
    }

    private static final String TABLE = "warehouse";
    private static final String PARENT = "parent_warehouse";

    private final JdbcClient jdbc;
    private final NestedSet tree;

    public WarehouseService(JdbcClient jdbc, NestedSet tree) {
        this.jdbc = jdbc;
        this.tree = tree;
    }

    public List<Warehouse> list() {
        return jdbc.sql("select name, warehouse_name, parent_warehouse, is_group, disabled, lft, rgt"
                        + " from warehouse order by lft")
                .query(Warehouse.class).list();
    }

    public Warehouse get(String name) {
        return jdbc.sql("select name, warehouse_name, parent_warehouse, is_group, disabled, lft, rgt"
                        + " from warehouse where name = :name")
                .param("name", name).query(Warehouse.class).optional()
                .orElseThrow(() -> new DocumentNotFound("Magazzino", name));
    }

    @Transactional
    public Warehouse create(String warehouseName, String parent, boolean isGroup) {
        if (warehouseName == null || warehouseName.isBlank()) {
            throw new ValidationError("Il nome del magazzino è obbligatorio");
        }
        String name = warehouseName.strip();
        if (count("select count(*) from warehouse where name = :n", name) > 0) {
            throw new ValidationError("Esiste già un magazzino " + name);
        }
        if (parent == null || parent.isBlank()) {
            parent = tree.rootOf(TABLE, PARENT);
        }
        validateParent(parent);
        jdbc.sql("insert into warehouse (name, warehouse_name, parent_warehouse, is_group)"
                        + " values (:name, :name, :parent, :group)")
                .param("name", name).param("parent", parent).param("group", isGroup).update();
        tree.rebuild(TABLE, PARENT);
        return get(name);
    }

    /** Modifica: padre, gruppo/foglia, attivo/disattivo. */
    @Transactional
    public Warehouse update(String name, String parent, boolean isGroup, boolean disabled) {
        Warehouse current = get(name);
        if (current.parentWarehouse() == null && parent != null) {
            throw new ValidationError("La radice dei magazzini non può avere un padre");
        }
        if (current.parentWarehouse() != null) {
            validateParent(parent);
            tree.validateLoop(TABLE, name, parent, "Il magazzino " + name);
        }
        if (disabled && !current.disabled()) {
            validateDisableWithStock(name);
        }
        if (isGroup != current.isGroup()) {
            validateGroupConversion(name, isGroup);
        }
        jdbc.sql("update warehouse set parent_warehouse = :parent, is_group = :group, disabled = :disabled"
                        + " where name = :name")
                .param("parent", current.parentWarehouse() == null ? null : parent)
                .param("group", isGroup).param("disabled", disabled).param("name", name).update();
        tree.rebuild(TABLE, PARENT);
        return get(name);
    }

    /** {@code on_trash}: si elimina solo un magazzino vuoto, senza movimenti e senza figli. */
    @Transactional
    public void delete(String name) {
        Warehouse warehouse = get(name);
        if (warehouse.parentWarehouse() == null) {
            throw new ValidationError("La radice dei magazzini non si può eliminare");
        }
        if (hasStock(name)) {
            throw new ValidationError("Il magazzino " + name + " non si può eliminare: contiene merce");
        }
        if (count("select count(*) from stock_ledger_entry where warehouse = :n", name) > 0) {
            throw new ValidationError("Il magazzino " + name + " non si può eliminare: ha dei movimenti");
        }
        if (count("select count(*) from warehouse where parent_warehouse = :n", name) > 0) {
            throw new ValidationError("Il magazzino " + name + " contiene altri magazzini");
        }
        jdbc.sql("delete from bin where warehouse = :n").param("n", name).update();
        jdbc.sql("delete from warehouse where name = :n").param("n", name).update();
        tree.rebuild(TABLE, PARENT);
    }

    /**
     * Nei documenti: il magazzino deve esistere, non essere un gruppo e non essere
     * disattivato (erpnext/stock/utils.py: is_group_warehouse, validate_disabled_warehouse).
     */
    public void validateForTransaction(String name) {
        Warehouse warehouse = get(name);
        if (warehouse.isGroup()) {
            throw new ValidationError("Il magazzino " + name + " è un gruppo: nei documenti va scelto un magazzino vero");
        }
        if (warehouse.disabled()) {
            throw new ValidationError("Il magazzino " + name + " è disattivato");
        }
    }

    private void validateParent(String parent) {
        if (parent == null) {
            throw new ValidationError("Il magazzino padre è obbligatorio");
        }
        Warehouse p = get(parent);
        if (!p.isGroup()) {
            throw new ValidationError("Il magazzino padre " + parent + " non è un gruppo");
        }
    }

    /** {@code validate_disable_with_stock}. */
    private void validateDisableWithStock(String name) {
        if (hasStock(name)) {
            throw new ValidationError("Il magazzino " + name + " non si può disattivare: contiene merce");
        }
    }

    /** {@code validate_group_conversion}. */
    private void validateGroupConversion(String name, boolean toGroup) {
        if (toGroup) {
            if (count("select count(*) from stock_ledger_entry where warehouse = :n", name) > 0 || hasStock(name)) {
                throw new ValidationError("Un magazzino con movimenti non può diventare un gruppo");
            }
            if (count("select count(*) from item where default_warehouse = :n", name) > 0
                    || count("select count(*) from stock_settings where default_warehouse = :n", name) > 0) {
                throw new ValidationError("Il magazzino " + name + " è predefinito per alcuni articoli: non può diventare un gruppo");
            }
        } else if (count("select count(*) from warehouse where parent_warehouse = :n", name) > 0) {
            throw new ValidationError("Un magazzino che contiene altri magazzini deve restare un gruppo");
        }
    }

    private boolean hasStock(String name) {
        return count("select count(*) from bin where warehouse = :n and actual_qty <> 0", name) > 0;
    }

    private long count(String sql, String name) {
        return jdbc.sql(sql).param("n", name).query(Long.class).single();
    }
}
