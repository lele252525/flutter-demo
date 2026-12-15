package it.appnegozi.shop.catalog;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Gestione del catalogo: solo titolari e commessi.
 * Il controllo del ruolo è in SecurityConfig (/api/manage/**).
 */
@RestController
@RequestMapping("/api/manage/products")
public class ManageProductController {

    private final CatalogRepository catalog;

    public ManageProductController(CatalogRepository catalog) {
        this.catalog = catalog;
    }

    /** Tutti i prodotti, anche quelli nascosti ai clienti. */
    @GetMapping
    public List<Product> all() {
        return catalog.findAllProducts();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Product create(@Valid @RequestBody CreateProductRequest request) {
        return catalog.insertProduct(request);
    }
}
