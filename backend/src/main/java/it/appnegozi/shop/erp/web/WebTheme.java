package it.appnegozi.shop.erp.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.List;

/**
 * Tema del gestionale (chiaro, scuro o come il computer), scelto da ogni utente
 * e ricordato dal browser in un cookie: è l'idea del vecchio CookieThemeResolver
 * di Spring MVC. Le pagine lo leggono con {@code ${@webTheme.current()}}.
 */
@Component("webTheme")
public class WebTheme {

    public static final String COOKIE = "gestionale_tema";
    public static final String LIGHT = "chiaro";
    public static final String DARK = "scuro";
    public static final String SYSTEM = "sistema";
    static final List<String> ALL = List.of(LIGHT, DARK, SYSTEM);

    /** Il tema della richiesta in corso; chiaro se non è mai stato scelto. */
    public String current() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return LIGHT;
        }
        Cookie[] cookies = attrs.getRequest().getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if (COOKIE.equals(c.getName()) && ALL.contains(c.getValue())) {
                    return c.getValue();
                }
            }
        }
        return LIGHT;
    }

    /** Salva la scelta nel browser per un anno (solo per le pagine del gestionale). */
    static void remember(String theme, HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE, theme)
                .path("/gestionale").maxAge(Duration.ofDays(365))
                .httpOnly(true).sameSite("Lax").secure(request.isSecure())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
