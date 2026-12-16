package it.appnegozi.shop.erp.manufacturing;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class WorkOrderRepository {

    private final JdbcClient jdbc;

    public WorkOrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Header(String name, LocalDate postingDate, String productionItem, String itemName, String stockUom,
                          String bom, int bomVersion, double qty, String warehouse, String status, double standardCost,
                          double materialCost, double operatingCost, double unitCost, String stockEntry,
                          String configuration, String configurationDescription, String remarks,
                          OffsetDateTime completedOn, String completedBy, OffsetDateTime reversedOn, String reversedBy,
                          String reversalReason, String owner) {
    }

    public Optional<WorkOrder> find(String name) {
        return jdbc.sql("""
                        select w.name, w.posting_date, w.production_item, i.item_name, i.stock_uom, w.bom, w.bom_version,
                               w.qty::float8 as qty, w.warehouse, w.status, w.standard_cost::float8 as standard_cost,
                               w.material_cost::float8 as material_cost, w.operating_cost::float8 as operating_cost,
                               w.unit_cost::float8 as unit_cost, w.stock_entry, w.configuration,
                               w.configuration_description, w.remarks, w.completed_on, w.completed_by, w.reversed_on,
                               w.reversed_by, w.reversal_reason, w.owner
                        from work_order w join item i on i.name = w.production_item where w.name = :n""")
                .param("n", name).query(Header.class).optional()
                .map(h -> new WorkOrder(h.name(), h.postingDate(), h.productionItem(), h.itemName(), h.stockUom(),
                        h.bom(), h.bomVersion(), h.qty(), h.warehouse(), h.status(), h.standardCost(), h.materialCost(),
                        h.operatingCost(), h.unitCost(), h.stockEntry(), h.configuration(),
                        h.configurationDescription(), h.remarks(), h.completedOn(), h.completedBy(), h.reversedOn(),
                        h.reversedBy(), h.reversalReason(), h.owner(), items(h.name())));
    }

    public List<WorkOrder.Item> items(String parent) {
        return jdbc.sql("""
                        select r.name, r.idx, r.bom_item, r.item_code, i.item_name, i.stock_uom,
                               r.required_qty::float8 as required_qty, r.consumed_qty::float8 as consumed_qty, r.remarks
                        from work_order_item r join item i on i.name = r.item_code
                        where r.parent = :p order by r.idx, r.item_code""")
                .param("p", parent).query(WorkOrder.Item.class).list();
    }

    public List<WorkOrder.Summary> list(String status, String item, Integer year, int limit) {
        return jdbc.sql("""
                        select w.name, w.posting_date, w.production_item, i.item_name, i.stock_uom, w.bom, w.bom_version,
                               w.qty::float8 as qty, w.warehouse, w.status, w.standard_cost::float8 as standard_cost,
                               w.unit_cost::float8 as unit_cost, w.configuration_description
                        from work_order w join item i on i.name = w.production_item
                        where (cast(:status as text) is null or w.status = :status)
                          and (cast(:item as text) is null or w.production_item = :item)
                          and (cast(:year as int) is null or extract(year from w.posting_date) = :year)
                        order by w.posting_date desc, w.name desc limit :limit""")
                .param("status", status).param("item", item).param("year", year).param("limit", limit)
                .query(WorkOrder.Summary.class).list();
    }

    public void insert(WorkOrder w) {
        jdbc.sql("""
                        insert into work_order (name, posting_date, production_item, bom, bom_version, qty, warehouse,
                            status, standard_cost, configuration, configuration_description, remarks, owner)
                        values (:n, :d, :item, :bom, :v, :q, :wh, 'Draft', :std, :conf, :confDesc, :rem, :owner)""")
                .param("n", w.name()).param("d", w.postingDate()).param("item", w.productionItem())
                .param("bom", w.bom()).param("v", w.bomVersion()).param("q", w.qty()).param("wh", w.warehouse())
                .param("std", w.standardCost()).param("conf", w.configuration())
                .param("confDesc", w.configurationDescription()).param("rem", w.remarks()).param("owner", w.owner())
                .update();
    }

    public void updateDraft(String name, LocalDate date, double qty, String warehouse, String remarks) {
        jdbc.sql("""
                        update work_order set posting_date = :d, qty = :q, warehouse = :wh, remarks = :rem, modified = now()
                        where name = :n""")
                .param("d", date).param("q", qty).param("wh", warehouse).param("rem", remarks).param("n", name).update();
    }

    public void replaceItems(String parent, List<WorkOrder.Item> items) {
        jdbc.sql("delete from work_order_item where parent = :p").param("p", parent).update();
        for (WorkOrder.Item i : items) {
            jdbc.sql("""
                            insert into work_order_item (parent, idx, bom_item, item_code, required_qty, consumed_qty, remarks)
                            values (:p, :idx, :bi, :item, :req, :cons, :rem)""")
                    .param("p", parent).param("idx", i.idx()).param("bi", i.bomItem()).param("item", i.itemCode())
                    .param("req", i.requiredQty()).param("cons", i.consumedQty()).param("rem", i.remarks()).update();
        }
    }

    public void updateItem(java.util.UUID name, double consumed, String remarks) {
        jdbc.sql("update work_order_item set consumed_qty = :c, remarks = :r where name = :n")
                .param("c", consumed).param("r", remarks).param("n", name).update();
    }

    public void complete(String name, String stockEntry, double material, double operating, double unit, String by) {
        jdbc.sql("""
                        update work_order set status = 'Completed', stock_entry = :se, material_cost = :m,
                            operating_cost = :o, unit_cost = :u, completed_on = now(), completed_by = :by, modified = now()
                        where name = :n""")
                .param("se", stockEntry).param("m", material).param("o", operating).param("u", unit)
                .param("by", by).param("n", name).update();
    }

    public void reverse(String name, String reason, String by) {
        jdbc.sql("""
                        update work_order set status = 'Reversed', reversed_on = now(), reversed_by = :by,
                            reversal_reason = :r, modified = now()
                        where name = :n""")
                .param("by", by).param("r", reason).param("n", name).update();
    }

    public void delete(String name) {
        jdbc.sql("delete from work_order where name = :n").param("n", name).update();
    }

    /**
     * Impegni sul Bin (come ERPNext): componenti delle bozze in "impegnato per la produzione",
     * prodotti delle bozze in "pianificato"; poi la quantità prevista.
     */
    public void refreshBins(Collection<String[]> itemWarehouses) {
        for (String[] iw : itemWarehouses) {
            jdbc.sql("""
                            insert into bin (item_code, warehouse, stock_uom)
                            select :item, :wh, stock_uom from item where name = :item and is_stock_item
                            on conflict (item_code, warehouse) do nothing""")
                    .param("item", iw[0]).param("wh", iw[1]).update();
            jdbc.sql("""
                            update bin set
                                reserved_qty_for_production = (
                                    select coalesce(sum(r.consumed_qty), 0) from work_order_item r
                                    join work_order w on w.name = r.parent
                                    where w.status = 'Draft' and w.warehouse = :wh and r.item_code = :item),
                                planned_qty = (
                                    select coalesce(sum(w.qty), 0) from work_order w
                                    where w.status = 'Draft' and w.warehouse = :wh and w.production_item = :item)
                            where item_code = :item and warehouse = :wh""")
                    .param("item", iw[0]).param("wh", iw[1]).update();
            jdbc.sql("""
                            update bin set projected_qty = actual_qty + ordered_qty + indented_qty + planned_qty
                                                           - reserved_qty - reserved_qty_for_production
                            where item_code = :item and warehouse = :wh""")
                    .param("item", iw[0]).param("wh", iw[1]).update();
        }
    }
}
