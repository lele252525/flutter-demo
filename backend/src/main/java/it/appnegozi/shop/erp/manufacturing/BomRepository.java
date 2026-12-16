package it.appnegozi.shop.erp.manufacturing;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Lettura e scrittura delle distinte (testata e tabelle figlie). */
@Repository
public class BomRepository {

    private final JdbcClient jdbc;

    public BomRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Header(String name, String item, String itemName, String stockUom, int version, String description,
                          String remarks, double quantity, String status, OffsetDateTime releasedOn, String releasedBy,
                          String owner) {
    }

    public Optional<Bom> find(String name) {
        return jdbc.sql("""
                        select b.name, b.item, i.item_name, i.stock_uom, b.version, b.description, b.remarks,
                               b.quantity::float8 as quantity, b.status, b.released_on, b.released_by, b.owner
                        from bom b join item i on i.name = b.item where b.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new Bom(h.name(), h.item(), h.itemName(), h.stockUom(), h.version(), h.description(),
                        h.remarks(), h.quantity(), h.status(), h.releasedOn(), h.releasedBy(), h.owner(),
                        rows(h.name()), operations(h.name()), parameters(h.name()), constraints(h.name())));
    }

    public List<Bom.Row> rows(String bom) {
        return jdbc.sql("""
                        select r.name, r.idx, r.item_code, i.item_name, i.stock_uom, r.qty::float8 as qty, r.uom,
                               r.conversion_factor::float8 as conversion_factor, r.scrap_pct::float8 as scrap_pct,
                               r.bom_view, r.variant_group, r.is_optional, r.is_default, r.parameter, r.remarks
                        from bom_item r join item i on i.name = r.item_code
                        where r.parent = :p order by r.idx, r.item_code""")
                .param("p", bom).query(Bom.Row.class).list();
    }

    public List<Bom.Operation> operations(String bom) {
        return jdbc.sql("""
                        select o.name, o.idx, o.workstation, w.workstation_name, o.description,
                               o.setup_time::float8 as setup_time, o.time_per_unit::float8 as time_per_unit,
                               o.tools, o.remarks
                        from bom_operation o join workstation w on w.name = o.workstation
                        where o.parent = :p order by o.idx""")
                .param("p", bom).query(Bom.Operation.class).list();
    }

    public List<Bom.Parameter> parameters(String bom) {
        return jdbc.sql("""
                        select code, description, uom, min_value::float8 as min_value, max_value::float8 as max_value,
                               default_value::float8 as default_value
                        from bom_parameter where parent = :p order by code""")
                .param("p", bom).query(Bom.Parameter.class).list();
    }

    public List<Bom.Constraint> constraints(String bom) {
        return jdbc.sql("""
                        select constraint_type, if_item, then_item, remarks from bom_constraint
                        where parent = :p order by constraint_type desc, if_item, then_item""")
                .param("p", bom).query(Bom.Constraint.class).list();
    }

    /** La versione in uso dell'articolo. */
    public Optional<String> releasedOf(String item) {
        return jdbc.sql("select name from bom where item = :i and status = 'Released'").param("i", item)
                .query(String.class).optional();
    }

    /** Articoli con almeno una distinta (in qualsiasi stato). */
    public boolean hasAnyBom(String item) {
        return jdbc.sql("select exists (select 1 from bom where item = :i)").param("i", item)
                .query(Boolean.class).single();
    }

    public int nextVersion(String item) {
        return jdbc.sql("select coalesce(max(version), 0) + 1 from bom where item = :i").param("i", item)
                .query(Integer.class).single();
    }

    public List<String> namesOf(String item) {
        return jdbc.sql("select name from bom where item = :i order by version desc").param("i", item)
                .query(String.class).list();
    }

    /** Tutte le distinte rilasciate: nome per articolo. */
    public List<String[]> released() {
        return jdbc.sql("select item, name from bom where status = 'Released' order by item")
                .query((rs, n) -> new String[]{rs.getString(1), rs.getString(2)}).list();
    }

    /** Elenco con il gruppo dell'articolo (le "categorie"). */
    public List<Bom.Summary> list(String status, String itemGroup, boolean withoutGroup, String text) {
        String like = text == null || text.isBlank() ? null : "%" + text.strip().toLowerCase() + "%";
        return jdbc.sql("""
                        select b.name, b.item, i.item_name, i.item_group, null as category, null as macro_category,
                               b.version, b.description, b.status, b.quantity::float8 as quantity,
                               (select count(*)::int from bom_item r where r.parent = b.name) as components,
                               (select count(*)::int from bom_operation o where o.parent = b.name) as operations,
                               i.is_planning_item as planning,
                               (exists (select 1 from bom_item r where r.parent = b.name
                                        and (r.variant_group is not null or r.is_optional))
                                or exists (select 1 from bom_parameter p where p.parent = b.name)) as configurable
                        from bom b join item i on i.name = b.item
                        where (cast(:status as text) is null or b.status = :status)
                          and (cast(:like as text) is null or lower(b.item) like :like or lower(i.item_name) like :like
                               or lower(coalesce(b.description, '')) like :like)
                          and (cast(:grp as text) is null or i.item_group in (
                               select c.name from item_group c, item_group p
                               where p.name = :grp and c.lft >= p.lft and c.rgt <= p.rgt))
                          and (not :without or i.item_group = (select name from item_group where parent_item_group is null))
                        order by b.item, b.version desc""")
                .param("status", status).param("like", like).param("grp", itemGroup).param("without", withoutGroup)
                .query(Bom.Summary.class).list();
    }

    // ---------- scrittura ----------

    public void insertHeader(Bom b) {
        jdbc.sql("""
                        insert into bom (name, item, version, description, remarks, quantity, status, owner)
                        values (:n, :i, :v, :d, :r, :q, 'Draft', :o)""")
                .param("n", b.name()).param("i", b.item()).param("v", b.version()).param("d", b.description())
                .param("r", b.remarks()).param("q", b.quantity()).param("o", b.owner()).update();
    }

    public void updateHeader(String name, String description, String remarks, double quantity) {
        jdbc.sql("update bom set description = :d, remarks = :r, quantity = :q, modified = now() where name = :n")
                .param("d", description).param("r", remarks).param("q", quantity).param("n", name).update();
    }

    public void replaceRows(String bom, List<Bom.Row> rows) {
        jdbc.sql("delete from bom_item where parent = :p").param("p", bom).update();
        for (Bom.Row r : rows) {
            jdbc.sql("""
                            insert into bom_item (name, parent, idx, item_code, qty, uom, conversion_factor, scrap_pct,
                                                  bom_view, variant_group, is_optional, is_default, parameter, remarks)
                            values (:id, :p, :idx, :item, :qty, :uom, :cf, :scrap, :view, :grp, :opt, :def, :par, :rem)""")
                    .param("id", r.name() == null ? UUID.randomUUID() : r.name()).param("p", bom)
                    .param("idx", r.idx()).param("item", r.itemCode()).param("qty", r.qty()).param("uom", r.uom())
                    .param("cf", r.conversionFactor()).param("scrap", r.scrapPct()).param("view", r.bomView())
                    .param("grp", r.variantGroup()).param("opt", r.isOptional()).param("def", r.isDefault())
                    .param("par", r.parameter()).param("rem", r.remarks()).update();
        }
    }

    public void replaceOperations(String bom, List<Bom.Operation> ops) {
        jdbc.sql("delete from bom_operation where parent = :p").param("p", bom).update();
        for (Bom.Operation o : ops) {
            jdbc.sql("""
                            insert into bom_operation (parent, idx, workstation, description, setup_time, time_per_unit,
                                                       tools, remarks)
                            values (:p, :idx, :w, :d, :s, :t, :tools, :r)""")
                    .param("p", bom).param("idx", o.idx()).param("w", o.workstation()).param("d", o.description())
                    .param("s", o.setupTime()).param("t", o.timePerUnit()).param("tools", o.tools())
                    .param("r", o.remarks()).update();
        }
    }

    public void replaceParameters(String bom, List<Bom.Parameter> params) {
        jdbc.sql("delete from bom_parameter where parent = :p").param("p", bom).update();
        for (Bom.Parameter p : params) {
            jdbc.sql("""
                            insert into bom_parameter (parent, code, description, uom, min_value, max_value, default_value)
                            values (:p, :c, :d, :u, :min, :max, :def)""")
                    .param("p", bom).param("c", p.code()).param("d", p.description()).param("u", p.uom())
                    .param("min", p.minValue()).param("max", p.maxValue()).param("def", p.defaultValue()).update();
        }
    }

    public void replaceConstraints(String bom, List<Bom.Constraint> constraints) {
        jdbc.sql("delete from bom_constraint where parent = :p").param("p", bom).update();
        for (Bom.Constraint c : constraints) {
            jdbc.sql("""
                            insert into bom_constraint (parent, constraint_type, if_item, then_item, remarks)
                            values (:p, :t, :i, :th, :r)""")
                    .param("p", bom).param("t", c.constraintType()).param("i", c.ifItem()).param("th", c.thenItem())
                    .param("r", c.remarks()).update();
        }
    }

    public void setStatus(String name, String status, String releasedBy) {
        jdbc.sql("""
                        update bom set status = :s, modified = now(),
                            released_on = case when :s = 'Released' and released_on is null then now() else released_on end,
                            released_by = case when :s = 'Released' and released_by is null then :by else released_by end
                        where name = :n""")
                .param("s", status).param("by", releasedBy).param("n", name).update();
    }

    public void delete(String name) {
        jdbc.sql("delete from bom where name = :n").param("n", name).update();
    }

    public boolean usedByWorkOrders(String name) {
        return jdbc.sql("select exists (select 1 from work_order where bom = :n)").param("n", name)
                .query(Boolean.class).single();
    }

    // ---------- dove si usa ----------

    /** Riga di distinta che contiene un articolo (qualsiasi versione e stato). */
    public record Usage(String bom, String item, String itemName, int version, String status, double qty,
                        String uom, String bomView, boolean conditioned) {
    }

    public List<Usage> whereUsed(String itemCode) {
        return jdbc.sql("""
                        select b.name as bom, b.item, i.item_name, b.version, b.status, r.qty::float8 as qty,
                               coalesce(r.uom, c.stock_uom) as uom, r.bom_view,
                               (r.variant_group is not null or r.is_optional) as conditioned
                        from bom_item r join bom b on b.name = r.parent join item i on i.name = b.item
                        join item c on c.name = r.item_code
                        where r.item_code = :c order by b.item, b.version desc""")
                .param("c", itemCode).query(Usage.class).list();
    }

    public boolean isComponentAnywhere(String itemCode) {
        return jdbc.sql("select exists (select 1 from bom_item where item_code = :c)").param("c", itemCode)
                .query(Boolean.class).single();
    }
}
