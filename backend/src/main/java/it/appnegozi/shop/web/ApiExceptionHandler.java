package it.appnegozi.shop.web;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/** Errori in formato JSON uniforme. */
// Solo per le API: il gestionale web ha le sue pagine d'errore (erp.web.WebExceptionAdvice)
@RestControllerAdvice(annotations = org.springframework.web.bind.annotation.RestController.class)
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse validation(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(snakeCase(error.getField()), error.getDefaultMessage()));
        return new ErrorResponse("VALIDATION_ERROR", "Dati non validi", fields);
    }

    /** Regola del gestionale non rispettata (frappe.throw in ERPNext). */
    @ExceptionHandler(ValidationError.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    ErrorResponse rule(ValidationError e) {
        return new ErrorResponse("VALIDATION_ERROR", e.getMessage());
    }

    /** Documento inesistente (frappe.DoesNotExistError in ERPNext). */
    @ExceptionHandler(DocumentNotFound.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse notFound(DocumentNotFound e) {
        return new ErrorResponse("NOT_FOUND", e.getMessage());
    }

    /** "categoryId" → "category_id": stessi nomi dei campi JSON. */
    private static String snakeCase(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }
}
