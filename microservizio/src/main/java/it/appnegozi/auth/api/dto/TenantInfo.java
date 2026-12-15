package it.appnegozi.auth.api.dto;

import it.appnegozi.auth.domain.Tenant;

import java.util.List;

/**
 * Configurazione PUBBLICA di un negozio: è ciò che l'app riceve quando il
 * cliente inserisce il codice. Non contiene mai dati del database.
 */
public record TenantInfo(
        String slug,
        String name,
        String primaryColor,
        List<String> modules,
        String apiBaseUrl) {

    public static TenantInfo from(Tenant tenant) {
        return new TenantInfo(
                tenant.slug,
                tenant.name,
                tenant.primaryColor,
                tenant.modules == null ? List.of() : List.of(tenant.modules),
                tenant.apiBaseUrl);
    }
}
