package it.appnegozi.auth.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Login di titolari e commessi.
 *
 * @param tenantSlug facoltativo: serve solo se l'utente lavora in più negozi
 */
public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password,
        String tenantSlug) {
}
