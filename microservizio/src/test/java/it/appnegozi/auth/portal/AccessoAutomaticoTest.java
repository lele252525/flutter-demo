package it.appnegozi.auth.portal;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import it.appnegozi.auth.repository.RefreshTokenRepository;
import it.appnegozi.auth.security.RefreshTokens;
import it.appnegozi.auth.service.TenantService;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/**
 * Accesso automatico dei commercianti: gettone di rinnovo da 30 giorni,
 * che il portale revoca quando serve.
 */
@QuarkusTest
class AccessoAutomaticoTest {

    private static final long TRENTA_GIORNI = 30L * 24 * 60 * 60;

    @Inject
    TenantService tenantService;

    @Inject
    RefreshTokenRepository refreshTokens;

    @Inject
    RefreshTokens refreshTokenGenerator;

    @Test
    void ilLoginDaUnGettoneDaTrentaGiorniEIlRinnovoNonLiAllunga() {
        Response login = login("titolare@demo.it", "demo1234");
        login.then().statusCode(200)
                .body("refresh_token", notNullValue())
                .body("refresh_expires_in", equalTo((int) TRENTA_GIORNI));

        refresh(login.path("refresh_token")).then().statusCode(200)
                .body("access_token", notNullValue())
                .body("role", equalTo("OWNER"))
                .body("tenant.slug", equalTo("otticarossi"))
                // il gettone resta lo stesso e la scadenza non si sposta
                .body("refresh_token", nullValue())
                .body("refresh_expires_in", lessThanOrEqualTo((int) TRENTA_GIORNI));
    }

    @Test
    void ilClienteNonRiceveGettone() {
        given().contentType(ContentType.JSON).body(Map.of("slug", "otticarossi"))
                .post("/api/auth/guest")
                .then().statusCode(200).body("refresh_token", nullValue());
    }

    @Test
    void gettoneInventatoRifiutato() {
        refresh("inventato").then().statusCode(401).body("code", equalTo("SESSION_EXPIRED"));
    }

    @Test
    void dopoTrentaGiorniServeLaPassword() {
        String token = login("staff@demo.it", "demo1234").path("refresh_token");
        // simula il passare del tempo: il gettone è scaduto ieri
        QuarkusTransaction.requiringNew().run(() -> refreshTokens.findByHash(refreshTokenGenerator.hash(token))
                .orElseThrow().expiresAt = OffsetDateTime.now().minusDays(1));

        refresh(token).then().statusCode(401).body("code", equalTo("SESSION_EXPIRED"));
        // il gettone scaduto viene cancellato
        QuarkusTransaction.requiringNew().run(() ->
                org.junit.jupiter.api.Assertions.assertTrue(
                        refreshTokens.findByHash(refreshTokenGenerator.hash(token)).isEmpty()));

        // con la password si riparte da 30 giorni
        login("staff@demo.it", "demo1234").then().statusCode(200)
                .body("refresh_expires_in", equalTo((int) TRENTA_GIORNI));
    }

    @Test
    void esciDisattivaIlGettone() {
        String token = login("titolare@demo.it", "demo1234").path("refresh_token");
        given().contentType(ContentType.JSON).body(Map.of("refresh_token", token))
                .post("/api/auth/logout").then().statusCode(204);
        refresh(token).then().statusCode(401);
    }

    @Test
    void ilPortaleRevocaLAccessoAutomatico() {
        PortalSession portal = PortalSession.admin();
        String email = "revoca." + UUID.randomUUID().toString().substring(0, 8) + "@demo.it";
        String userPage = portal.submit("/portale/utenti/nuovo", "/portale/utenti/nuovo",
                        Map.of("email", email, "displayName", "Prova revoca", "password", "password-1"))
                .getHeader("Location").replaceAll("\\?.*", "");
        UUID boutique = tenantService.findActiveBySlug("boutiqueanna").id;
        String tenantPage = "/portale/negozi/" + boutique;
        portal.submit(tenantPage, tenantPage + "/staff", Map.of("staffEmail", email, "staffRole", "STAFF"));

        // 1. password cambiata dal portale: il vecchio gettone non vale più
        String primo = login(email, "password-1").path("refresh_token");
        refresh(primo).then().statusCode(200);
        portal.submit(userPage, userPage + "/password", Map.of("password", "password-2"));
        refresh(primo).then().statusCode(401);

        // 2. utente disattivato
        String secondo = login(email, "password-2").path("refresh_token");
        portal.submit(userPage, userPage + "/stato", Map.of("enabled", "false"));
        refresh(secondo).then().statusCode(401);
        portal.submit(userPage, userPage + "/stato", Map.of("enabled", "true"));

        // 3. tolto dallo staff del negozio
        String terzo = login(email, "password-2").path("refresh_token");
        refresh(terzo).then().statusCode(200);
        String membershipId = portal.get(tenantPage).asString()
                .replaceAll("(?s).*/staff/([0-9a-f-]{36})/rimuovi.*", "$1");
        portal.submit(tenantPage, tenantPage + "/staff/" + membershipId + "/rimuovi", Map.of());
        refresh(terzo).then().statusCode(401);
    }

    @Test
    void negozioSospesoBloccaIlRinnovo() {
        PortalSession portal = PortalSession.admin();
        // un negozio usa e getta con un titolare tutto suo
        Map<String, Object> form = new java.util.HashMap<>(Map.of(
                "slug", "sospeso-" + UUID.randomUUID().toString().substring(0, 6),
                "name", "Negozio da sospendere", "primaryColor", "#123456", "catalog", "on",
                "apiBaseUrl", "http://10.0.2.2:8082", "databaseMode", "esistente",
                "jdbcUrl", "jdbc:postgresql://127.0.0.1:1/x"));
        form.put("dbUsername", "x");
        form.put("dbPassword", "x");
        String tenantPage = portal.submit("/portale/negozi/nuovo", "/portale/negozi/nuovo", form)
                .getHeader("Location").replaceAll("\\?.*", "");
        String email = "sospeso." + UUID.randomUUID().toString().substring(0, 8) + "@demo.it";
        portal.submit("/portale/utenti/nuovo", "/portale/utenti/nuovo",
                Map.of("email", email, "displayName", "", "password", "password-1"));
        portal.submit(tenantPage, tenantPage + "/staff", Map.of("staffEmail", email, "staffRole", "OWNER"));

        String token = login(email, "password-1").path("refresh_token");
        refresh(token).then().statusCode(200).body("expires_in", greaterThan(0));
        portal.submit(tenantPage, tenantPage + "/stato", Map.of("status", "SUSPENDED"));
        refresh(token).then().statusCode(401);
    }

    private static Response login(String email, String password) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", password))
                .post("/api/auth/login");
    }

    private static Response refresh(String refreshToken) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("refresh_token", refreshToken))
                .post("/api/auth/refresh");
    }
}
