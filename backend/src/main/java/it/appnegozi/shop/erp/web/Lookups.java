package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.item.ItemService;
import it.appnegozi.shop.erp.stock.warehouse.WarehouseService;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.List;

/** Le liste per le tendine dei moduli (magazzini, gruppi, unità, marchi, articoli). */
@Component
public class Lookups {

    private final SetupService setup;
    private final WarehouseService warehouses;
    private final ItemService items;

    public Lookups(SetupService setup, WarehouseService warehouses, ItemService items) {
        this.setup = setup;
        this.warehouses = warehouses;
        this.items = items;
    }

    /** Magazzini veri e attivi: quelli usabili nei documenti. */
    public List<WarehouseService.Warehouse> leafWarehouses() {
        return warehouses.list().stream().filter(w -> !w.isGroup() && !w.disabled()).toList();
    }

    public void forItems(Model model) {
        model.addAttribute("groups", setup.itemGroups());
        model.addAttribute("uoms", setup.uoms().stream().filter(SetupService.Uom::enabled).toList());
        model.addAttribute("brands", setup.brands());
        model.addAttribute("warehouses", leafWarehouses());
        model.addAttribute("barcodeTypes", List.of("EAN", "EAN-13", "EAN-8", "UPC-A", "GTIN", "ISBN", "CODE-39"));
    }

    public void forDocuments(Model model) {
        model.addAttribute("warehouses", leafWarehouses());
        model.addAttribute("uoms", setup.uoms().stream().filter(SetupService.Uom::enabled).toList());
        model.addAttribute("itemOptions", activeItems());
    }

    public List<ItemRepository.ItemRow> activeItems() {
        return items.search(null, null, false, 500);
    }
}
