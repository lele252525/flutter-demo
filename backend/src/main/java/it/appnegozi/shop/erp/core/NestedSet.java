/*
 * Tradotto da Frappe Framework (frappe/utils/nestedset.py: rebuild_tree, rebuild_node,
 * validate_loop, validate_one_root, get_root_of). Copyright (c) Frappe Technologies Pvt. Ltd.
 * and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; l'albero si ricostruisce tutto a ogni modifica
 * (le tabelle di un negozio sono piccole).
 */
package it.appnegozi.shop.erp.core;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Alberi a "insiemi annidati" (nested set), come in Frappe: ogni nodo ha
 * {@code lft} e {@code rgt}, e i discendenti di un nodo sono quelli con
 * {@code lft} compreso tra i suoi {@code lft} e {@code rgt}. Così "tutti i
 * magazzini sotto Negozio" è una sola query, senza ricorsione.
 *
 * <p>Si usa solo con nomi di tabella e colonna scritti nel codice, mai con
 * valori arrivati da fuori.
 */
@Component
public class NestedSet {

    private final JdbcClient jdbc;

    public NestedSet(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code rebuild_tree}: ricalcola lft e rgt di tutto l'albero. */
    public void rebuild(String table, String parentField) {
        Map<String, List<String>> children = new HashMap<>();
        List<String> roots = new ArrayList<>();
        jdbc.sql("select name, " + parentField + " from " + table + " order by name")
                .query(rs -> {
                    String name = rs.getString(1);
                    String parent = rs.getString(2);
                    if (parent == null) {
                        roots.add(name);
                    } else {
                        children.computeIfAbsent(parent, k -> new ArrayList<>()).add(name);
                    }
                });
        int right = 1;
        for (String root : roots) {
            right = rebuildNode(table, root, right, children);
        }
    }

    /** {@code rebuild_node}: numera un nodo e i suoi figli (visita in profondità). */
    private int rebuildNode(String table, String name, int left, Map<String, List<String>> children) {
        int right = left + 1;
        for (String child : children.getOrDefault(name, List.of())) {
            right = rebuildNode(table, child, right, children);
        }
        jdbc.sql("update " + table + " set lft = :lft, rgt = :rgt where name = :name")
                .param("lft", left).param("rgt", right).param("name", name).update();
        return right + 1;
    }

    /** {@code validate_loop}: un nodo non può finire sotto se stesso o un suo discendente. */
    public void validateLoop(String table, String name, String newParent, String label) {
        if (newParent == null) {
            return;
        }
        if (name.equals(newParent)) {
            throw new ValidationError(label + " non può stare sotto se stesso");
        }
        boolean descendant = jdbc.sql("select exists (select 1 from " + table + " p, " + table + " n"
                        + " where n.name = :name and p.name = :parent and p.lft > n.lft and p.rgt < n.rgt)")
                .param("name", name).param("parent", newParent).query(Boolean.class).single();
        if (descendant) {
            throw new ValidationError(label + " non può stare sotto un suo sotto-elemento");
        }
    }

    /** {@code get_root_of}: la radice dell'albero (il nodo senza padre). */
    public String rootOf(String table, String parentField) {
        return jdbc.sql("select name from " + table + " where " + parentField + " is null order by lft limit 1")
                .query(String.class).optional().orElse(null);
    }

    /** {@code validate_one_root}: una sola radice per albero. */
    public void validateOneRoot(String table, String parentField, String label) {
        long roots = jdbc.sql("select count(*) from " + table + " where " + parentField + " is null")
                .query(Long.class).single();
        if (roots > 1) {
            throw new ValidationError("Può esserci una sola radice in " + label);
        }
    }

    /** Il nodo e tutti quelli sotto di lui. */
    public List<String> descendantsAndSelf(String table, String name) {
        return jdbc.sql("select c.name from " + table + " c, " + table + " p where p.name = :name"
                        + " and c.lft >= p.lft and c.rgt <= p.rgt order by c.lft")
                .param("name", name).query(String.class).list();
    }
}
