package it.appnegozi.auth;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasKey;

/** Il test parte con un Postgres vero in Docker (Dev Services) e i dati demo. */
@QuarkusTest
class TenantResourceTest {

    @Test
    void risolveIlNegozioDalCodiceAncheMaiuscoloEConSpazi() {
        given().when().get("/api/tenants/ OTTICAROSSI ")
                .then().statusCode(200)
                .body("slug", equalTo("otticarossi"))
                .body("name", equalTo("Ottica Rossi"))
                .body("primary_color", equalTo("#1E5AA8"))
                .body("modules", contains("catalog", "promotions"))
                .body("api_base_url", equalTo("http://10.0.2.2:8082"))
                // mai dati del database verso l'app
                .body("$", not(hasKey("jdbc_url")));
    }

    @Test
    void codiceInesistenteDa404() {
        given().when().get("/api/tenants/pizzeria")
                .then().statusCode(404)
                .body("code", equalTo("TENANT_NOT_FOUND"));
    }

    @Test
    void codiceNonValidoDa404() {
        given().when().get("/api/tenants/x;drop")
                .then().statusCode(404);
    }

    @Test
    void negozioSospesoNonVieneTrovato() {
        given().when().get("/api/tenants/negoziochiuso")
                .then().statusCode(404);
    }
}
