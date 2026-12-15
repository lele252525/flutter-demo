package it.appnegozi.auth.portal;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import it.appnegozi.auth.api.dto.DatasourceInfo;
import it.appnegozi.auth.service.TenantService;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Test del portale di amministrazione, sul Postgres usa e getta dei test. */
@QuarkusTest
class PortalTest {

    @Inject
    TenantService tenantService;

    // ---------------------------------------------------------------- accesso

    @Test
    void senzaAccessoSiVieneMandatiAlLogin() {
        given().redirects().follow(false).get("/portale/negozi")
                .then().statusCode(302)
                .header("Location", containsString("/portale/login"));
    }

    @Test
    void laPaginaDiAccessoELaGraficaSonoPubbliche() {
        given().get("/portale/login").then().statusCode(200).body(containsString("j_security_check"));
        given().get("/portale/static/portale.css").then().statusCode(200);
    }

    @Test
    void passwordSbagliataTornaAlLoginConErrore() {
        given().redirects().follow(false)
                .formParam("j_username", "admin@demo.it")
                .formParam("j_password", "sbagliata")
                .post("/j_security_check")
                .then().statusCode(302)
                .header("Location", containsString("errore=1"));
    }

    @Test
    void unCommercianteNonPuoEntrareNelPortale() {
        // titolare@demo.it esiste come utente dell'app, ma non è un amministratore
        given().redirects().follow(false)
                .formParam("j_username", "titolare@demo.it")
                .formParam("j_password", "demo1234")
                .post("/j_security_check")
                .then().header("Location", containsString("errore=1"));
    }

    @Test
    void cruscottoConINumeriDellaPiattaforma() {
        PortalSession.admin().get("/portale").then().statusCode(200)
                .body(containsString("negozi attivi"))
                .body(containsString("admin@demo.it"));
    }

    @Test
    void esciCancellaLaSessione() {
        Response response = PortalSession.admin().submit("/portale", "/portale/esci", Map.of());
        assertEquals(303, response.statusCode());
        assertTrue(response.getHeader("Location").contains("uscito=1"));
        var credentialCookies = response.getHeaders().getValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("quarkus-credential="))
                .toList();
        // l'ultimo cookie di sessione inviato deve essere quello che lo cancella
        assertTrue(!credentialCookies.isEmpty() && credentialCookies.getLast().contains("Max-Age=0"),
                credentialCookies.toString());
    }

    // ---------------------------------------------------------------- negozi

    @Test
    void creaUnNegozioConDatabaseAutomatico() throws Exception {
        PortalSession portal = PortalSession.admin();
        Response response = portal.submit("/portale/negozi/nuovo", "/portale/negozi/nuovo", tenantForm("Pizzeria-Test", "nuovo"));
        assertEquals(303, response.statusCode(), response.asString());
        String location = response.getHeader("Location");
        assertTrue(location.contains("esito=negozio-creato"), location);

        // la pagina del negozio
        portal.get(location).then().statusCode(200)
                .body(containsString("PIZZERIA-TEST"))
                .body(containsString("Negozio creato"));

        // l'app lo trova subito con il codice
        given().get("/api/tenants/PIZZERIA-TEST").then().statusCode(200)
                .body("name", equalTo("Pizzeria di prova"))
                .body("primary_color", equalTo("#D32F2F"));

        // il database esiste davvero e il suo utente ci entra con la password salvata (cifrata)
        UUID id = UUID.fromString(location.replaceAll(".*/negozi/([0-9a-f-]+).*", "$1"));
        DatasourceInfo ds = tenantService.datasourceOf(id);
        assertEquals("tenant_pizzeria_test", ds.username());
        try (var connection = DriverManager.getConnection(ds.jdbcUrl(), ds.username(), ds.password());
             ResultSet rs = connection.createStatement().executeQuery("select current_database()")) {
            rs.next();
            assertEquals("tenant_pizzeria_test", rs.getString(1));
        }

        // "Verifica connessione" dal portale
        portal.submit(location, "/portale/negozi/" + id + "/database/verifica", Map.of())
                .then().statusCode(200).body(containsString("Collegamento riuscito"));
    }

    @Test
    void codiceGiaUsatoMostraLErroreSulCampo() {
        Response response = PortalSession.admin()
                .submit("/portale/negozi/nuovo", "/portale/negozi/nuovo", tenantForm("otticarossi", "nuovo"));
        assertEquals(422, response.statusCode());
        assertTrue(response.asString().contains("Codice già usato"));
    }

    @Test
    void negozioConDatabaseEsistenteSospesoERiattivato() {
        PortalSession portal = PortalSession.admin();
        Map<String, Object> form = tenantForm("negozio-esterno", "esistente");
        form.put("jdbcUrl", "jdbc:postgresql://127.0.0.1:1/inesistente");
        form.put("dbUsername", "utente");
        form.put("dbPassword", "segreta");
        String location = portal.submit("/portale/negozi/nuovo", "/portale/negozi/nuovo", form).getHeader("Location");
        String base = location.substring(0, location.indexOf('?'));

        // la password del database non compare mai nella pagina
        portal.get(base).then().body(not(containsString("segreta")));
        // il database indicato non risponde: il portale lo dice
        portal.submit(base, base + "/database/verifica", Map.of())
                .then().body(containsString("Collegamento non riuscito"));

        given().get("/api/tenants/negozio-esterno").then().statusCode(200);
        portal.submit(base, base + "/stato", Map.of("status", "SUSPENDED")).then().statusCode(303);
        given().get("/api/tenants/negozio-esterno").then().statusCode(404);
        portal.submit(base, base + "/stato", Map.of("status", "ACTIVE")).then().statusCode(303);
        given().get("/api/tenants/negozio-esterno").then().statusCode(200);
    }

    @Test
    void senzaTokenCsrfIlModuloVieneRifiutato() {
        Response response = PortalSession.admin()
                .submitWithoutCsrf("/portale/negozi/nuovo", tenantForm("attacco-csrf", "nuovo"));
        assertTrue(response.statusCode() >= 400, "atteso un errore, ricevuto " + response.statusCode());
        given().get("/api/tenants/attacco-csrf").then().statusCode(404);
    }

    // ---------------------------------------------------------------- utenti

    @Test
    void utenteCreatoAggiuntoAlloStaffEPoiGestito() {
        PortalSession portal = PortalSession.admin();
        String email = "nuovo.titolare." + UUID.randomUUID().toString().substring(0, 8) + "@demo.it";

        // 1. crea l'utente
        Response created = portal.submit("/portale/utenti/nuovo", "/portale/utenti/nuovo",
                Map.of("email", email, "displayName", "Nuovo Titolare", "password", "password-iniziale"));
        assertEquals(303, created.statusCode(), created.asString());
        String userPage = created.getHeader("Location").replaceAll("\\?.*", "");

        // 2. aggiunto come titolare di Boutique Anna
        UUID boutique = tenantService.findActiveBySlug("boutiqueanna").id;
        portal.submit("/portale/negozi/" + boutique, "/portale/negozi/" + boutique + "/staff",
                Map.of("staffEmail", email, "staffRole", "OWNER")).then().statusCode(303);
        apiLogin(email, "password-iniziale", "boutiqueanna").then().statusCode(200).body("role", equalTo("OWNER"));

        // 3. password cambiata dal portale: la vecchia non vale più
        portal.submit(userPage, userPage + "/password", Map.of("password", "password-nuova"))
                .then().statusCode(303);
        apiLogin(email, "password-iniziale", "boutiqueanna").then().statusCode(401);
        apiLogin(email, "password-nuova", "boutiqueanna").then().statusCode(200);

        // 4. utente disattivato: non entra più
        portal.submit(userPage, userPage + "/stato", Map.of("enabled", "false")).then().statusCode(303);
        apiLogin(email, "password-nuova", "boutiqueanna").then().statusCode(401);

        // 5. tutto finisce nel registro, senza password
        portal.get("/portale/attivita").then().statusCode(200)
                .body(containsString("Utente creato"))
                .body(containsString("Staff aggiunto"))
                .body(containsString("Password cambiata"))
                .body(containsString("Utente disattivato"))
                .body(not(containsString("password-nuova")));
    }

    @Test
    void passwordTroppoCortaVieneRifiutata() {
        Response response = PortalSession.admin().submit("/portale/utenti/nuovo", "/portale/utenti/nuovo",
                Map.of("email", "corta@demo.it", "displayName", "", "password", "123"));
        assertEquals(422, response.statusCode());
        assertTrue(response.asString().contains("Almeno 8 caratteri"));
    }

    @Test
    void staffConEmailSconosciutaMostraUnErrore() {
        UUID ottica = tenantService.findActiveBySlug("otticarossi").id;
        Response response = PortalSession.admin().submit("/portale/negozi/" + ottica,
                "/portale/negozi/" + ottica + "/staff", Map.of("staffEmail", "nessuno@demo.it", "staffRole", "STAFF"));
        assertEquals(422, response.statusCode());
        assertTrue(response.asString().contains("Nessun utente con questa email"));
    }

    // ---------------------------------------------------------------- supporto

    private static Map<String, Object> tenantForm(String slug, String databaseMode) {
        Map<String, Object> form = new HashMap<>();
        form.put("slug", slug);
        form.put("name", "Pizzeria di prova");
        form.put("primaryColor", "#d32f2f");
        form.put("catalog", "on");
        form.put("apiBaseUrl", "http://10.0.2.2:8082");
        form.put("databaseMode", databaseMode);
        return form;
    }

    private static io.restassured.response.Response apiLogin(String email, String password, String tenantSlug) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", password, "tenant_slug", tenantSlug))
                .post("/api/auth/login");
    }
}
