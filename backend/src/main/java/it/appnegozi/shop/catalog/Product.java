package it.appnegozi.shop.catalog;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Prodotto come lo riceve l'app. In JSON diventa snake_case
 * (tenant_id, category_id, image_url), come il modello Product di Flutter.
 */
public record Product(
        UUID id,
        UUID tenantId,
        UUID categoryId,
        String sku,
        Map<String, String> name,
        Map<String, String> description,
        BigDecimal price,
        boolean visible,
        String imageUrl) {
}
