package it.appnegozi.auth;

import io.quarkus.test.junit.QuarkusTest;
import it.appnegozi.auth.repository.TenantDatasourceRepository;
import it.appnegozi.auth.repository.TenantRepository;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class InternalResourceTest {

    @Inject
    TenantRepository tenants;

    @Inject
    TenantDatasourceRepository datasources;

    @Test
    void ilBackendOttieneIlDatabaseDelNegozio() {
        UUID id = otticaId();
        given().header("X-Internal-Api-Key", "dev-internal-key")
                .when().get("/internal/tenants/" + id + "/datasource")
                .then().statusCode(200)
                .body("slug", equalTo("otticarossi"))
                .body("jdbc_url", equalTo("jdbc:postgresql://localhost:5433/tenant_otticarossi"))
                .body("username", equalTo("tenant_otticarossi"))
                .body("password", equalTo("dev-otticarossi"));
    }

    @Test
    void senzaChiaveInternaAccessoNegato() {
        UUID id = otticaId();
        given().when().get("/internal/tenants/" + id + "/datasource")
                .then().statusCode(401);
        given().header("X-Internal-Api-Key", "sbagliata")
                .when().get("/internal/tenants/" + id + "/datasource")
                .then().statusCode(401);
    }

    @Test
    @Transactional
    void nelCatalogoLaPasswordESalvataCifrata() {
        String stored = datasources.findById(otticaId()).dbPasswordEncrypted;
        assertNotEquals("dev-otticarossi", stored);
        assertTrue(stored.length() > 20);
    }

    @Transactional
    UUID otticaId() {
        return tenants.findActiveBySlug("otticarossi").orElseThrow().id;
    }
}
