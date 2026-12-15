package it.appnegozi.auth.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import it.appnegozi.auth.domain.Role;

import java.util.List;

/**
 * Risposta di login e accesso ospite. Due casi:
 * <ul>
 *   <li>accesso riuscito: access_token, expires_in, role, tenant</li>
 *   <li>l'utente lavora in più negozi: tenant_selection_required = true e la
 *       lista "tenants"; l'app ripete il login indicando tenant_slug</li>
 * </ul>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        boolean tenantSelectionRequired,
        String accessToken,
        String tokenType,
        Long expiresIn,
        Role role,
        TenantInfo tenant,
        List<TenantInfo> tenants) {

    public static AuthResponse token(String accessToken, long expiresIn, Role role, TenantInfo tenant) {
        return new AuthResponse(false, accessToken, "Bearer", expiresIn, role, tenant, null);
    }

    public static AuthResponse selection(List<TenantInfo> tenants) {
        return new AuthResponse(true, null, null, null, null, null, tenants);
    }
}
