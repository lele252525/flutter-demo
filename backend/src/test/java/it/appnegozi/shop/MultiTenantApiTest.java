package it.appnegozi.shop;

import it.appnegozi.shop.config.AppProperties;
import it.appnegozi.shop.config.SecurityConfig;
import it.appnegozi.shop.tenancy.TenantDatasource;
import it.appnegozi.shop.tenancy.TenantDirectory;
import it.appnegozi.shop.tenancy.TenantUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.DriverManager;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test con un Postgres VERO in Docker e tre database di negozio separati:
 * Ottica Rossi e Boutique Anna (con i dati demo) e un negozio vuoto.
 * Il microservizio è sostituito da un mock, i token sono firmati da TestTokens.
 */
@SpringBootTest(properties = {
        "AUTH_SERVICE_URL=http://localhost:1",
        "INTERNAL_API_KEY=test",
        "app.tenancy.demo-data=true"})
@AutoConfigureMockMvc
class MultiTenantApiTest {

    static final UUID OTTICA = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    static final UUID BOUTIQUE = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");
    static final UUID VUOTO = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000003");
    static final UUID SOSPESO = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000004");

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    static {
        POSTGRES.start();
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            for (String db : new String[]{"tenant_otticarossi", "tenant_boutiqueanna", "tenant_negoziovuoto"}) {
                statement.execute("create database " + db);
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration
    static class TestSecurity {
        /** Stesse regole di produzione, ma con la chiave pubblica di test. */
        @Bean
        @Primary
        JwtDecoder testJwtDecoder(AppProperties properties) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(TestTokens.publicKey()).build();
            decoder.setJwtValidator(SecurityConfig.tokenValidator(properties.jwt()));
            return decoder;
        }
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TenantDirectory directory;

    @BeforeEach
    void directoryKnowsTheShops() {
        when(directory.datasourceOf(any())).thenAnswer(call -> {
            UUID id = call.getArgument(0);
            if (id.equals(OTTICA)) return datasource(id, "otticarossi");
            if (id.equals(BOUTIQUE)) return datasource(id, "boutiqueanna");
            if (id.equals(VUOTO)) return datasource(id, "negoziovuoto");
            throw new TenantUnavailableException(id);
        });
    }

    // ---------- Isolamento tra negozi ----------

    @Test
    void ilClienteVedeSoloIProdottiVisibiliDelSuoNegozio() throws Exception {
        as(TestTokens.token(OTTICA, "otticarossi", "CUSTOMER"), "/api/products")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name.it", containsInAnyOrder("Occhiali da sole", "Lenti a contatto mensili")))
                .andExpect(jsonPath("$[0].tenant_id").value(OTTICA.toString()))
                .andExpect(jsonPath("$[*].name.it", not(hasItem("Montatura in titanio")))); // nascosto
    }

    @Test
    void unAltroNegozioVedeSoloIProdottiSuoi() throws Exception {
        as(TestTokens.token(BOUTIQUE, "boutiqueanna", "CUSTOMER"), "/api/products")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name.it", containsInAnyOrder("Borsa in pelle", "Foulard di seta")));
    }

    @Test
    void categorieEPromozioniAttive() throws Exception {
        as(TestTokens.token(OTTICA, "otticarossi", "CUSTOMER"), "/api/categories")
                .andExpect(jsonPath("$[*].name.en", containsInAnyOrder("Glasses", "Lenses")));
        as(TestTokens.token(OTTICA, "otticarossi", "CUSTOMER"), "/api/promotions")
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title.it").value("Sconto 20% sugli occhiali da sole"));
        as(TestTokens.token(BOUTIQUE, "boutiqueanna", "CUSTOMER"), "/api/promotions")
                .andExpect(jsonPath("$", hasSize(0)));
    }

    // ---------- Ruoli ----------

    @Test
    void ilCommessoVedeAncheIProdottiNascosti() throws Exception {
        as(TestTokens.token(OTTICA, "otticarossi", "STAFF"), "/api/manage/products")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].name.it", hasItem("Montatura in titanio")));
    }

    @Test
    void ilClienteNonPuoGestireIlCatalogo() throws Exception {
        as(TestTokens.token(OTTICA, "otticarossi", "CUSTOMER"), "/api/manage/products")
                .andExpect(status().isForbidden());
    }

    @Test
    void ilTitolareCreaUnProdottoCheIlClienteVede() throws Exception {
        String owner = TestTokens.token(VUOTO, "negoziovuoto", "OWNER");
        mvc.perform(post("/api/manage/products")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": {"it": "Tazza", "en": "Mug"}, "price": 12.50, "sku": "TAZ-01"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name.en").value("Mug"))
                .andExpect(jsonPath("$.price").value(12.5))
                .andExpect(jsonPath("$.visible").value(true));

        as(TestTokens.token(VUOTO, "negoziovuoto", "CUSTOMER"), "/api/products")
                .andExpect(jsonPath("$[*].sku", hasItem("TAZ-01")));
    }

    @Test
    void prodottoNonValidoDa400() throws Exception {
        mvc.perform(post("/api/manage/products")
                        .header("Authorization", "Bearer " + TestTokens.token(VUOTO, "negoziovuoto", "OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": {"en": "Only English"}, "price": -1}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.price").exists())
                .andExpect(jsonPath("$.fields.name_in_italian").exists());
    }

    // ---------- Token ----------

    @Test
    void senzaTokenDa401() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenNonValidiDanno401() throws Exception {
        as(TestTokens.forgedToken(OTTICA, "otticarossi", "OWNER"), "/api/products")
                .andExpect(status().isUnauthorized());
        as(TestTokens.expiredToken(OTTICA, "otticarossi", "OWNER"), "/api/products")
                .andExpect(status().isUnauthorized());
        as(TestTokens.tokenForOtherAudience(OTTICA, "otticarossi", "OWNER"), "/api/products")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void negozioSospesoDa403() throws Exception {
        as(TestTokens.token(SOSPESO, "sospeso", "CUSTOMER"), "/api/products")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TENANT_UNAVAILABLE"));
    }

    @Test
    void healthCheckPubblico() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    private ResultActions as(String token, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer " + token));
    }

    private static TenantDatasource datasource(UUID id, String slug) {
        String url = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/tenant_" + slug;
        return new TenantDatasource(id, slug, url, POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
