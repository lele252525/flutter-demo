package it.appnegozi.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

/** Il cliente entra come ospite inserendo il codice del negozio. */
public record GuestRequest(@NotBlank String slug) {
}
