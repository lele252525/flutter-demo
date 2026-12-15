package it.appnegozi.shop.tenancy;

import java.util.UUID;

/** Dove si trova il database di un negozio (risposta dell'API interna del microservizio). */
public record TenantDatasource(UUID tenantId, String slug, String jdbcUrl, String username, String password) {

    @Override
    public String toString() {
        // la password non deve mai finire nei log
        return "TenantDatasource[tenantId=" + tenantId + ", slug=" + slug + ", jdbcUrl=" + jdbcUrl + "]";
    }
}
