package it.appnegozi.auth.api.dto;

/** Corpo delle risposte di errore, es. {"code":"TENANT_NOT_FOUND","message":"..."}. */
public record ErrorResponse(String code, String message) {
}
