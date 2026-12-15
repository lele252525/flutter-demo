package it.appnegozi.auth.portal;

import io.restassured.response.Response;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;

/**
 * Simula un browser che usa il portale: fa il login, conserva il cookie di
 * sessione e, prima di inviare un modulo, legge il token CSRF dalla pagina.
 */
final class PortalSession {

    private static final Pattern CSRF_FIELD = Pattern.compile("name=\"(csrf[^\"]*)\" value=\"([^\"]+)\"");

    private final String sessionCookie;

    private PortalSession(String sessionCookie) {
        this.sessionCookie = sessionCookie;
    }

    static PortalSession login(String email, String password) {
        Response response = given().redirects().follow(false)
                .formParam("j_username", email)
                .formParam("j_password", password)
                .post("/j_security_check");
        String cookie = response.getCookie("quarkus-credential");
        if (cookie == null) {
            throw new AssertionError("Login non riuscito: " + response.getStatusCode() + " " + response.getHeader("Location"));
        }
        return new PortalSession(cookie);
    }

    static PortalSession admin() {
        return login("admin@demo.it", "demo1234");
    }

    Response get(String path) {
        return given().redirects().follow(false).cookie("quarkus-credential", sessionCookie).get(path);
    }

    /** Apre la pagina che contiene il modulo (per avere il token CSRF) e lo invia. */
    Response submit(String pagePath, String actionPath, Map<String, ?> fields) {
        Response page = get(pagePath);
        Matcher m = CSRF_FIELD.matcher(page.asString());
        if (!m.find()) {
            throw new AssertionError("Token CSRF non trovato in " + pagePath + " (HTTP " + page.getStatusCode() + ")");
        }
        var request = given().redirects().follow(false)
                .cookie("quarkus-credential", sessionCookie)
                .formParam(m.group(1), m.group(2))
                .formParams(fields);
        String csrfCookie = page.getCookie("csrf-token");
        if (csrfCookie != null) {
            request.cookie("csrf-token", csrfCookie);
        }
        return request.post(actionPath);
    }

    /** Invio senza token CSRF: come farebbe un sito malevolo. */
    Response submitWithoutCsrf(String actionPath, Map<String, ?> fields) {
        return given().redirects().follow(false)
                .cookie("quarkus-credential", sessionCookie)
                .formParams(fields)
                .post(actionPath);
    }
}
