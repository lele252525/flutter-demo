package it.appnegozi.shop.web;

import java.util.Map;

/** Corpo delle risposte di errore: stesso formato del microservizio. */
public record ErrorResponse(String code, String message, Map<String, String> fields) {

    public ErrorResponse(String code, String message) {
        this(code, message, null);
    }
}
