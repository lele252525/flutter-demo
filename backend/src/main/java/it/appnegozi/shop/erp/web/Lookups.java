package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.item.ItemService;
import it.appnegozi.shop.erp.stock.price.PriceService;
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
    private final PriceService prices;

    public Lookups(SetupService setup, WarehouseService warehouses, ItemService items, PriceService prices) {
        this.setup = setup;
        this.warehouses = warehouses;
        this.items = items;
        this.prices = prices;
    }

    /** Listini di vendita attivi (per il listino del cliente e le impostazioni). */
    public List<PriceService.PriceList> sellingPriceLists() {
        return prices.priceLists().stream().filter(l -> l.selling() && l.enabled()).toList();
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

    /** Gruppo nell'albero delle categorie: profondità 1 = macrocategoria (la radice è esclusa). */
    public record GroupOption(String name, int depth, boolean isGroup) {
        public String label() {
            return "\u00a0\u00a0".repeat(Math.max(0, depth - 1)) + name;
        }
    }

    /** Le categorie in ordine d'albero, con la profondità per il rientro nelle tendine. */
    public List<GroupOption> categoryTree() {
        List<GroupOption> out = new java.util.ArrayList<>();
        java.util.Deque<Integer> open = new java.util.ArrayDeque<>();
        for (SetupService.ItemGroup g : setup.itemGroups()) {
            while (!open.isEmpty() && open.peek() < g.lft()) open.pop();
            if (g.parentItemGroup() != null) out.add(new GroupOption(g.name(), open.size(), g.isGroup()));
            open.push(g.rgt());
        }
        return out;
    }

    public List<ItemRepository.ItemRow> activeItems() {
        return items.search(null, null, false, 500);
    }
}
