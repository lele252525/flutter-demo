package it.appnegozi.auth.api.dto;

import jakarta.validation.constraints.NotBlank;

/** L'app chiede un nuovo token (o esce) presentando il gettone di rinnovo. */
public record RefreshRequest(@NotBlank String refreshToken) {
}
