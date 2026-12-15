package it.appnegozi.auth.portal;

import it.appnegozi.auth.domain.Tenant;

import java.util.ArrayList;
import java.util.List;

/**
 * I campi del modulo "negozio", così come arrivano dal browser.
 * Serve anche per ripresentare il modulo con i valori inseriti quando c'è un errore.
 */
public record TenantForm(
        String slug,
        String name,
        String primaryColor,
        boolean catalog,
        boolean promotions,
        String apiBaseUrl) {

    public static TenantForm empty(String defaultApiBaseUrl) {
        return new TenantForm("", "", "#3F51B5", true, false, defaultApiBaseUrl);
    }

    public static TenantForm of(Tenant tenant) {
        List<String> modules = tenant.modules == null ? List.of() : List.of(tenant.modules);
        return new TenantForm(tenant.slug, tenant.name, tenant.primaryColor,
                modules.contains("catalog"), modules.contains("promotions"), tenant.apiBaseUrl);
    }

    public String[] modules() {
        List<String> modules = new ArrayList<>();
        if (catalog) {
            modules.add("catalog");
        }
        if (promotions) {
            modules.add("promotions");
        }
        return modules.toArray(String[]::new);
    }
}
