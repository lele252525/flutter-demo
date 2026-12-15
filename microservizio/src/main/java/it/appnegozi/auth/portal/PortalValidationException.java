package it.appnegozi.auth.portal;

import java.util.Map;

/**
 * Dati di un modulo del portale non validi.
 * La mappa contiene "nome del campo" → "messaggio da mostrare sotto il campo".
 */
public class PortalValidationException extends RuntimeException {

    private final Map<String, String> errors;

    public PortalValidationException(Map<String, String> errors) {
        super("Dati non validi: " + errors.keySet());
        this.errors = Map.copyOf(errors);
    }

    public static PortalValidationException of(String field, String message) {
        return new PortalValidationException(Map.of(field, message));
    }

    public Map<String, String> errors() {
        return errors;
    }
}
