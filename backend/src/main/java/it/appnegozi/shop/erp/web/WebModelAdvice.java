package it.appnegozi.shop.erp.web;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Dati comuni a tutte le pagine del gestionale (come un interceptor che riempie il model). */
@ControllerAdvice(basePackageClasses = WebModelAdvice.class)
public class WebModelAdvice {

    @ModelAttribute("user")
    public WebUser user() {
        return current();
    }

    /** L'utente in sessione, o null. */
    public static WebUser current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof WebUser user ? user : null;
    }
}
