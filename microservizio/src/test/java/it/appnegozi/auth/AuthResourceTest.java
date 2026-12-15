package it.appnegozi.auth;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import it.appnegozi.auth.security.JwtKeys;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.util.Base64;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static it.appnegozi.auth.dev.DemoDataSeeder.DEMO_PASSWORD;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class AuthResourceTest {

    @Inject
    JwtKeys keys;

    @Test
    void ospiteRiceveUnTokenDaCliente() {
        String token = given().contentType(ContentType.JSON)
                .body(Map.of("slug", "BoutiqueAnna"))
                .when().post("/api/auth/guest")
                .then().statusCode(200)
                .body("role", equalTo("CUSTOMER"))
                .body("tenant.slug", equalTo("boutiqueanna"))
                .body("token_type", equalTo("Bearer"))
                .extract().path("access_token");

        Map<String, Object> claims = verifyAndRead(token);
        assertEquals("CUSTOMER", claims.get("role"));
        assertEquals("boutiqueanna", claims.get("tenant_slug"));
        assertTrue(claims.get("sub").toString().startsWith("guest:"));
    }

    @Test
    void ospiteConCodiceSbagliatoDa404() {
        given().contentType(ContentType.JSON)
                .body(Map.of("slug", "pizzeria"))
                .when().post("/api/auth/guest")
                .then().statusCode(404);
    }

    @Test
    void titolareFaLoginNelSuoNegozio() {
        String token = login("Titolare@Demo.it", DEMO_PASSWORD, null)
                .then().statusCode(200)
                .body("tenant_selection_required", equalTo(false))
                .body("role", equalTo("OWNER"))
                .body("tenant.slug", equalTo("otticarossi"))
                .body("expires_in", equalTo(8 * 3600))
                .extract().path("access_token");

        Map<String, Object> claims = verifyAndRead(token);
        assertEquals("OWNER", claims.get("role"));
        assertEquals("app-negozi", claims.get("aud"));
        assertEquals("https://auth.appnegozi.local", claims.get("iss"));
    }

    @Test
    void commessoHaRuoloStaff() {
        login("staff@demo.it", DEMO_PASSWORD, null)
                .then().statusCode(200)
                .body("role", equalTo("STAFF"));
    }

    @Test
    void passwordSbagliataEdEmailInesistenteDannoLoStessoErrore() {
        login("titolare@demo.it", "sbagliata", null)
                .then().statusCode(401)
                .body("code", equalTo("INVALID_CREDENTIALS"));
        login("nessuno@demo.it", "sbagliata", null)
                .then().statusCode(401)
                .body("code", equalTo("INVALID_CREDENTIALS"));
    }

    @Test
    void utenteConPiuNegoziDeveScegliere() {
        login("multi@demo.it", DEMO_PASSWORD, null)
                .then().statusCode(200)
                .body("tenant_selection_required", equalTo(true))
                .body("access_token", nullValue())
                .body("tenants", hasSize(2))
                .body("tenants.slug", containsInAnyOrder("otticarossi", "boutiqueanna"));

        login("multi@demo.it", DEMO_PASSWORD, "boutiqueanna")
                .then().statusCode(200)
                .body("role", equalTo("OWNER"))
                .body("tenant.slug", equalTo("boutiqueanna"))
                .body("access_token", notNullValue());
    }

    @Test
    void nonSiPuoEntrareInUnNegozioDoveNonSiLavora() {
        login("staff@demo.it", DEMO_PASSWORD, "boutiqueanna")
                .then().statusCode(401);
    }

    @Test
    void richiestaNonValidaDa400() {
        login("non-una-email", "", null)
                .then().statusCode(400);
    }

    @Test
    void jwksPubblicaLaChiavePubblica() {
        given().when().get("/.well-known/jwks.json")
                .then().statusCode(200)
                .body("keys", hasSize(1))
                .body("keys[0].kty", equalTo("RSA"))
                .body("keys[0].kid", equalTo(keys.keyId()));
    }

    private static io.restassured.response.Response login(String email, String password, String tenantSlug) {
        var body = new java.util.HashMap<String, Object>();
        body.put("email", email);
        body.put("password", password);
        if (tenantSlug != null) {
            body.put("tenant_slug", tenantSlug);
        }
        return given().contentType(ContentType.JSON).body(body).when().post("/api/auth/login");
    }

    /** Verifica la firma RS256 con la chiave pubblica e restituisce i dati del token. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> verifyAndRead(String token) {
        try {
            String[] parts = token.split("\\.");
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(keys.publicKey());
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            assertTrue(verifier.verify(Base64.getUrlDecoder().decode(parts[2])), "firma non valida");

            String json = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            return io.restassured.path.json.JsonPath.from(json).getMap("$");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
