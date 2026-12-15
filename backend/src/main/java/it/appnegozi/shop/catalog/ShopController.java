package it.appnegozi.shop.catalog;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Vetrina: quello che vede il cliente (e chiunque abbia un token del negozio). */
@RestController
@RequestMapping("/api")
public class ShopController {

    private final CatalogRepository catalog;

    public ShopController(CatalogRepository catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/products")
    public List<Product> products() {
        return catalog.findVisibleProducts();
    }

    @GetMapping("/categories")
    public List<Category> categories() {
        return catalog.findCategories();
    }

    @GetMapping("/promotions")
    public List<Promotion> promotions() {
        return catalog.findActivePromotions();
    }
}
