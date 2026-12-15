package it.appnegozi.shop.catalog;

import it.appnegozi.shop.tenancy.TenantContext;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Accesso al database del negozio con SQL esplicito (JdbcClient).
 * Nessun filtro per negozio nelle query: la connessione arriva GIÀ dal
 * database del negozio giusto (vedi TenantRoutingDataSource).
 */
@Repository
public class CatalogRepository {

    private static final String PRODUCT_COLUMNS =
            "id, category_id, sku, name::text, description::text, price, visible, image_path";

    private final JdbcClient jdbc;
    private final LocalizedText text;

    public CatalogRepository(JdbcClient jdbc, LocalizedText text) {
        this.jdbc = jdbc;
        this.text = text;
    }

    public List<Product> findVisibleProducts() {
        return jdbc.sql("select " + PRODUCT_COLUMNS + " from product where visible order by name->>'it'")
                .query(productMapper())
                .list();
    }

    public List<Product> findAllProducts() {
        return jdbc.sql("select " + PRODUCT_COLUMNS + " from product order by name->>'it'")
                .query(productMapper())
                .list();
    }

    public Product insertProduct(CreateProductRequest request) {
        return jdbc.sql("""
                        insert into product (category_id, sku, name, description, price, visible)
                        values (:categoryId, :sku, cast(:name as jsonb), cast(:description as jsonb), :price, :visible)
                        returning\s""" + PRODUCT_COLUMNS)
                .param("categoryId", request.categoryId())
                .param("sku", request.sku())
                .param("name", text.write(request.name()))
                .param("description", text.write(request.description()))
                .param("price", request.price())
                .param("visible", request.visible() == null || request.visible())
                .query(productMapper())
                .single();
    }

    public List<Category> findCategories() {
        return jdbc.sql("select id, name::text, position from category order by position")
                .query((rs, i) -> new Category(
                        rs.getObject("id", UUID.class),
                        text.read(rs.getString("name")),
                        rs.getInt("position")))
                .list();
    }

    /** Promozioni valide adesso. */
    public List<Promotion> findActivePromotions() {
        return jdbc.sql("""
                        select id, title::text, body::text, valid_from, valid_to from promotion
                        where valid_from <= now() and (valid_to is null or valid_to > now())
                        order by valid_from desc""")
                .query((rs, i) -> new Promotion(
                        rs.getObject("id", UUID.class),
                        text.read(rs.getString("title")),
                        text.read(rs.getString("body")),
                        rs.getObject("valid_from", OffsetDateTime.class),
                        rs.getObject("valid_to", OffsetDateTime.class)))
                .list();
    }

    private RowMapper<Product> productMapper() {
        UUID tenantId = TenantContext.require().id();
        return (rs, i) -> new Product(
                rs.getObject("id", UUID.class),
                tenantId,
                rs.getObject("category_id", UUID.class),
                rs.getString("sku"),
                text.read(rs.getString("name")),
                text.read(rs.getString("description")),
                rs.getBigDecimal("price"),
                rs.getBoolean("visible"),
                rs.getString("image_path")); // diventerà un URL quando ci sarà l'archivio immagini
    }
}
