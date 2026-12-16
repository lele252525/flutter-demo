/*
 * Tradotto da ERPNext (erpnext/setup/doctype/uom/uom.py, item_group/item_group.py,
 * brand/brand.py). Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.setup;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.NestedSet;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Anagrafiche di base: unità di misura, gruppi articolo, marchi. */
@Service
public class SetupService {

    public record Uom(String name, boolean mustBeWholeNumber, boolean enabled) {
    }

    public record ItemGroup(String name, String parentItemGroup, boolean isGroup, int lft, int rgt) {
    }

    public record Brand(String name, String description) {
    }

    private static final String ITEM_GROUP = "item_group";

    private final JdbcClient jdbc;
    private final NestedSet tree;

    public SetupService(JdbcClient jdbc, NestedSet tree) {
        this.jdbc = jdbc;
        this.tree = tree;
    }

    // ---------- Unità di misura ----------

    public List<Uom> uoms() {
        return jdbc.sql("select name, must_be_whole_number, enabled from uom order by name")
                .query(Uom.class).list();
    }

    @Transactional
    public Uom saveUom(Uom uom) {
        String name = requireName(uom.name(), "Il nome dell'unità di misura");
        jdbc.sql("""
                        insert into uom (name, must_be_whole_number, enabled) values (:name, :whole, :enabled)
                        on conflict (name) do update set must_be_whole_number = :whole, enabled = :enabled""")
                .param("name", name).param("whole", uom.mustBeWholeNumber()).param("enabled", uom.enabled())
                .update();
        return new Uom(name, uom.mustBeWholeNumber(), uom.enabled());
    }

    /** {@code uom.py}: nei documenti si usano solo unità abilitate. */
    public Uom requireEnabledUom(String name) {
        Uom uom = jdbc.sql("select name, must_be_whole_number, enabled from uom where name = :name")
                .param("name", name).query(Uom.class).optional()
                .orElseThrow(() -> new DocumentNotFound("Unità di misura", name));
        if (!uom.enabled()) {
            throw new ValidationError("L'unità di misura " + name + " è disattivata");
        }
        return uom;
    }

    // ---------- Gruppi articolo (albero) ----------

    public List<ItemGroup> itemGroups() {
        return jdbc.sql("select name, parent_item_group, is_group, lft, rgt from item_group order by lft")
                .query(ItemGroup.class).list();
    }

    @Transactional
    public ItemGroup createItemGroup(String name, String parent, boolean isGroup) {
        name = requireName(name, "Il nome del gruppo");
        if (exists(ITEM_GROUP, name)) {
            throw new ValidationError("Esiste già un gruppo articolo " + name);
        }
        // item_group.py validate: senza padre va sotto la radice
        if (parent == null || parent.isBlank()) {
            parent = tree.rootOf(ITEM_GROUP, "parent_item_group");
        }
        requireGroupParent(ITEM_GROUP, parent, "Il gruppo");
        if (groupLevel(parent) + 1 > MAX_GROUP_LEVELS) {
            throw new ValidationError("I gruppi arrivano al massimo a " + MAX_GROUP_LEVELS + " livelli: "
                    + parent + " è già all'ultimo");
        }
        jdbc.sql("insert into item_group (name, parent_item_group, is_group) values (:name, :parent, :group)")
                .param("name", name).param("parent", parent).param("group", isGroup).update();
        tree.rebuild(ITEM_GROUP, "parent_item_group");
        tree.validateOneRoot(ITEM_GROUP, "parent_item_group", "Gruppi articolo");
        return itemGroup(name);
    }

    @Transactional
    public ItemGroup moveItemGroup(String name, String newParent) {
        itemGroup(name);
        requireGroupParent(ITEM_GROUP, newParent, "Il gruppo");
        tree.validateLoop(ITEM_GROUP, name, newParent, "Il gruppo " + name);
        if (groupLevel(newParent) + subtreeHeight(name) > MAX_GROUP_LEVELS) {
            throw new ValidationError("Spostando " + name + " sotto " + newParent + " si supererebbero i "
                    + MAX_GROUP_LEVELS + " livelli di gruppi");
        }
        jdbc.sql("update item_group set parent_item_group = :parent where name = :name")
                .param("parent", newParent).param("name", name).update();
        tree.rebuild(ITEM_GROUP, "parent_item_group");
        return itemGroup(name);
    }

    /** Come le categorie dell'MVP: macrocategoria (livello 1) e fino a 4 livelli sotto. */
    public static final int MAX_GROUP_LEVELS = 5;

    /** Livello del gruppo: 0 la radice, 1 una macrocategoria, ... */
    private int groupLevel(String name) {
        return jdbc.sql("""
                        select count(*)::int from item_group p, item_group g
                        where g.name = :n and p.lft < g.lft and p.rgt > g.rgt""")
                .param("n", name).query(Integer.class).single();
    }

    /** Quanti livelli occupa il gruppo con i suoi sottogruppi (1 se non ne ha). */
    private int subtreeHeight(String name) {
        return jdbc.sql("""
                        select coalesce(max((select count(*) from item_group p where p.lft < d.lft and p.rgt > d.rgt)), 0)::int
                               - (select count(*) from item_group p, item_group g
                                  where g.name = :n and p.lft < g.lft and p.rgt > g.rgt)::int + 1
                        from item_group d, item_group g
                        where g.name = :n and d.lft >= g.lft and d.rgt <= g.rgt""")
                .param("n", name).query(Integer.class).single();
    }

    @Transactional
    public void deleteItemGroup(String name) {
        ItemGroup group = itemGroup(name);
        if (group.parentItemGroup() == null) {
            throw new ValidationError("La radice dei gruppi non si può eliminare");
        }
        if (count("select count(*) from item_group where parent_item_group = :n", name) > 0) {
            throw new ValidationError("Il gruppo " + name + " contiene altri gruppi");
        }
        if (count("select count(*) from item where item_group = :n", name) > 0) {
            throw new ValidationError("Il gruppo " + name + " è usato da alcuni articoli");
        }
        jdbc.sql("delete from item_group where name = :n").param("n", name).update();
        tree.rebuild(ITEM_GROUP, "parent_item_group");
    }

    public ItemGroup itemGroup(String name) {
        return jdbc.sql("select name, parent_item_group, is_group, lft, rgt from item_group where name = :name")
                .param("name", name).query(ItemGroup.class).optional()
                .orElseThrow(() -> new DocumentNotFound("Gruppo articolo", name));
    }

    // ---------- Marchi ----------

    public List<Brand> brands() {
        return jdbc.sql("select name, description from brand order by name").query(Brand.class).list();
    }

    @Transactional
    public Brand saveBrand(Brand brand) {
        String name = requireName(brand.name(), "Il nome del marchio");
        jdbc.sql("""
                        insert into brand (name, description) values (:name, :description)
                        on conflict (name) do update set description = :description""")
                .param("name", name).param("description", brand.description()).update();
        return new Brand(name, brand.description());
    }

    @Transactional
    public void deleteBrand(String name) {
        if (count("select count(*) from item where brand = :n", name) > 0) {
            throw new ValidationError("Il marchio " + name + " è usato da alcuni articoli");
        }
        jdbc.sql("delete from brand where name = :n").param("n", name).update();
    }

    // ---------- comuni ----------

    /** Il padre deve esistere ed essere un gruppo (warehouse.py: validate_parent_warehouse). */
    void requireGroupParent(String table, String parent, String label) {
        if (parent == null) {
            return;
        }
        Boolean isGroup = jdbc.sql("select is_group from " + table + " where name = :p").param("p", parent)
                .query(Boolean.class).optional()
                .orElseThrow(() -> new ValidationError(label + " padre " + parent + " non esiste"));
        if (!isGroup) {
            throw new ValidationError(parent + " non è un gruppo: non può contenere altri elementi");
        }
    }

    private boolean exists(String table, String name) {
        return count("select count(*) from " + table + " where name = :n", name) > 0;
    }

    private long count(String sql, String name) {
        return jdbc.sql(sql).param("n", name).query(Long.class).single();
    }

    static String requireName(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ValidationError(label + " è obbligatorio");
        }
        String name = value.strip();
        if (name.length() > 140) {
            throw new ValidationError(label + " è troppo lungo (massimo 140 caratteri)");
        }
        return name;
    }
}
