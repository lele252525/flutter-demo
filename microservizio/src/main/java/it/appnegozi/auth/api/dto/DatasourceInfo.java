package it.appnegozi.auth.api.dto;

import java.util.UUID;

/**
 * Dove si trova il database di un negozio, con la password in chiaro.
 * Restituito SOLO dall'API interna al backend dei negozi, mai all'app.
 */
public record DatasourceInfo(
        UUID tenantId,
        String slug,
        String jdbcUrl,
        String username,
        String password) {
}
