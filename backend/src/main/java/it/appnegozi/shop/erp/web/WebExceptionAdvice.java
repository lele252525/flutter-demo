package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Errori del gestionale web mostrati come pagina (non come JSON). */
@ControllerAdvice(basePackageClasses = WebExceptionAdvice.class)
public class WebExceptionAdvice {

    private static final Logger LOG = LoggerFactory.getLogger(WebExceptionAdvice.class);

    @ExceptionHandler(DocumentNotFound.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(DocumentNotFound e, Model model) {
        model.addAttribute("user", WebModelAdvice.current()); // qui i @ModelAttribute non girano
        model.addAttribute("title", "Non trovato");
        model.addAttribute("message", e.getMessage());
        return "gestionale/errore";
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String forbidden(Model model) {
        model.addAttribute("user", WebModelAdvice.current()); // qui i @ModelAttribute non girano
        model.addAttribute("title", "Riservato al titolare");
        model.addAttribute("message", "Questa operazione può farla solo il titolare del negozio.");
        return "gestionale/errore";
    }

    /** Indirizzo scritto male (parametro mancante o non valido). */
    @ExceptionHandler({org.springframework.web.bind.ServletRequestBindingException.class,
            org.springframework.beans.TypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String badRequest(Model model) {
        model.addAttribute("user", WebModelAdvice.current());
        model.addAttribute("title", "Richiesta non valida");
        model.addAttribute("message", "L'indirizzo della pagina non è corretto.");
        return "gestionale/errore";
    }

    /** Qualsiasi altro guasto: si registra nel log e si mostra una pagina, non lo stack. */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String unexpected(Exception e, Model model) {
        LOG.error("Errore nel gestionale web", e);
        model.addAttribute("user", WebModelAdvice.current());
        model.addAttribute("title", "Qualcosa non ha funzionato");
        model.addAttribute("message", "Riprova tra poco. Se succede ancora, avvisa l'assistenza.");
        return "gestionale/errore";
    }

    /** Errore di validazione fuori da un modulo (es. un link vecchio): pagina con il messaggio. */
    @ExceptionHandler(ValidationError.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public String invalid(ValidationError e, Model model) {
        model.addAttribute("user", WebModelAdvice.current()); // qui i @ModelAttribute non girano
        model.addAttribute("title", "Operazione non possibile");
        model.addAttribute("message", e.getMessage());
        return "gestionale/errore";
    }
}
