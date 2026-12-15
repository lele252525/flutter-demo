package it.appnegozi.shop.catalog;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record Promotion(
        UUID id,
        Map<String, String> title,
        Map<String, String> body,
        OffsetDateTime validFrom,
        OffsetDateTime validTo) {
}
