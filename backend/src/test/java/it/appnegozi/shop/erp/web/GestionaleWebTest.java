package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.TestTokens;
import it.appnegozi.shop.config.AppProperties;
import it.appnegozi.shop.config.SecurityConfig;
import it.appnegozi.shop.tenancy.TenantDatasource;
import it.appnegozi.shop.tenancy.TenantDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gestionale web: le pagine si generano, i moduli salvano, i permessi tengono.
 * L'accesso vero passa dal microservizio; qui l'utente si mette direttamente
 * in sessione (come farebbe il LoginController dopo il login).
 */
@SpringBootTest(properties = {"AUTH_SERVICE_URL=http://localhost:1", "INTERNAL_API_KEY=test"})
@AutoConfigureMockMvc
class GestionaleWebTest {

    static final UUID SHOP = UUID.fromString("cccccccc-0000-0000-0000-000000000001");
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    static {
        POSTGRES.start();
        try (var c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var s = c.createStatement()) {
            s.execute("create database tenant_web");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration
    static class TestSecurity {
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
    void shop() {
        when(directory.datasourceOf(any())).thenReturn(new TenantDatasource(SHOP, "web",
                "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/tenant_web",
                POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    static MockHttpServletRequestBuilder as(String role, MockHttpServletRequestBuilder request) {
        WebUser user = new WebUser("u-" + role, role.toLowerCase() + "@negozio.it", SHOP, "web", "Bottega di prova", role);
        return request.with(authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role)))));
    }

    String page(String url) throws Exception {
        return mvc.perform(as("OWNER", get(url))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    String newItem(String code, String barcode) throws Exception {
        mvc.perform(as("OWNER", post("/gestionale/articoli/nuovo")).with(csrf())
                        .param("itemCode", code).param("itemName", "Caffè " + code)
                        .param("standardRate", "3.50").param("valuationRate", "1.5")
                        .param("stockItem", "true").param("_stockItem", "on")
                        .param("barcodes[0].barcode", barcode == null ? "" : barcode)
                        .param("uoms[0].uom", "Conf").param("uoms[0].conversionFactor", "6"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/gestionale/articoli/" + code));
        return code;
    }

    @Test
    void senzaAccessoSiVaAlLogin() throws Exception {
        mvc.perform(get("/gestionale/articoli")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/gestionale/accesso"));
        mvc.perform(get("/gestionale/accesso")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Accedi")));
    }

    @Test
    void tutteLePagineSiAprono() throws Exception {
        newItem("PAG-1", null);
        for (String url : List.of("/gestionale", "/gestionale/articoli", "/gestionale/articoli/nuovo",
                "/gestionale/articoli/PAG-1", "/gestionale/movimenti", "/gestionale/movimenti/nuovo?tipo=carico",
                "/gestionale/movimenti/nuovo?tipo=scarico", "/gestionale/movimenti/nuovo?tipo=trasferimento",
                "/gestionale/inventari", "/gestionale/inventari/nuovo", "/gestionale/inventari/nuovo?iniziale=true",
                "/gestionale/giacenze", "/gestionale/giacenze?zero=true", "/gestionale/registro",
                "/gestionale/impostazioni", "/gestionale/lotti", "/gestionale/lotti?vista=scadenza",
                "/gestionale/lotti?vista=scaduti", "/gestionale/lotti?vista=tutti", "/gestionale/seriali",
                "/gestionale/seriali?stato=tutti", "/gestionale/riordino", "/gestionale/disponibilita",
                "/gestionale/disponibilita?mancanti=true", "/gestionale/anzianita",
                "/gestionale/articoli?filtro=sottoscorta", "/gestionale/articoli?filtro=scadenza",
                "/gestionale/articoli?filtro=modelli")) {
            assertThat(page(url)).as(url).contains("Bottega di prova");
        }
    }

    @Test
    void caricoDalModuloConCodiceABarreEInventario() throws Exception {
        newItem("WEB-CAF", "8001234567897");

        // carico confermato scrivendo il codice a barre al posto del codice articolo
        String location = mvc.perform(as("STAFF", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Receipt").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "8001234567897").param("rows[0].qty", "4").param("rows[0].rate", "1.2")
                        .param("rows[1].item", "").param("azione", "conferma"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/gestionale/movimenti/MAT-STE-");
        assertThat(page(location)).contains("Confermato", "Caffè WEB-CAF", "4,80 €");

        assertThat(page("/gestionale/giacenze")).contains("Caffè WEB-CAF", "4 Pz", "4,80 €");
        assertThat(page("/gestionale/articoli/WEB-CAF")).contains("Listino vendita", "3,50 €", location.substring(location.lastIndexOf('/') + 1));

        // scarico di troppa merce: il modulo torna indietro con il messaggio
        String body = mvc.perform(as("STAFF", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Issue").param("fromWarehouse", "Negozio")
                        .param("rows[0].item", "WEB-CAF").param("rows[0].qty", "9").param("azione", "conferma"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("Servono altre 5 unità");

        // inventario: ne contiamo 10
        String reco = mvc.perform(as("OWNER", post("/gestionale/inventari/nuovo")).with(csrf())
                        .param("purpose", "Stock Reconciliation").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "WEB-CAF").param("rows[0].qty", "10").param("azione", "conferma"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(reco).startsWith("/gestionale/inventari/MAT-RECO-");
        assertThat(page(reco)).contains("Confermato", "+6");
        assertThat(page("/gestionale/registro?articolo=WEB-CAF")).contains("inventario", "+4");

        String csv = mvc.perform(as("OWNER", get("/gestionale/giacenze.csv"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).contains("WEB-CAF;Caffè WEB-CAF;Prodotti;Negozio;10;Pz");
    }

    @Test
    void lottiSerialiEVariantiDalGestionale() throws Exception {
        // articolo a lotti con scadenza e riordino, dal modulo
        mvc.perform(as("OWNER", post("/gestionale/articoli/nuovo")).with(csrf())
                        .param("itemCode", "WEB-LAT").param("itemName", "Latte fresco").param("stockItem", "true")
                        .param("hasBatchNo", "true").param("hasExpiryDate", "true")
                        .param("reorderLevels[0].warehouse", "Negozio").param("reorderLevels[0].warehouseReorderLevel", "10")
                        .param("reorderLevels[0].warehouseReorderQty", "24").param("reorderLevels[0].materialRequestType", "Purchase"))
                .andExpect(status().is3xxRedirection());
        String in = mvc.perform(as("STAFF", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Receipt").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "WEB-LAT").param("rows[0].qty", "6").param("rows[0].rate", "1")
                        .param("rows[0].batchNo", "L-WEB-1").param("rows[0].expiryDate", "2099-01-31")
                        .param("azione", "conferma"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(page(in)).contains("Lotto L-WEB-1", "31/01/2099");
        assertThat(page("/gestionale/lotti/L-WEB-1")).contains("Latte fresco", "6 Pz", "Movimenti del lotto");
        assertThat(page("/gestionale/articoli/WEB-LAT")).contains("Lotti in magazzino", "L-WEB-1", "A lotti con scadenza");
        assertThat(page("/gestionale/riordino")).contains("Latte fresco", "24 Pz");
        assertThat(page("/gestionale/articoli?filtro=sottoscorta")).contains("Latte fresco");
        assertThat(page("/gestionale")).contains("Da guardare", "1 articolo da riordinare");

        // numeri di serie
        mvc.perform(as("OWNER", post("/gestionale/articoli/nuovo")).with(csrf())
                        .param("itemCode", "WEB-TEL").param("itemName", "Telefono").param("stockItem", "true")
                        .param("hasSerialNo", "true"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(as("STAFF", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Receipt").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "WEB-TEL").param("rows[0].qty", "2").param("rows[0].rate", "100")
                        .param("rows[0].serialNo", "IMEI-1\nIMEI-2").param("azione", "conferma"))
                .andExpect(status().is3xxRedirection());
        assertThat(page("/gestionale/seriali")).contains("IMEI-1", "IMEI-2", "In magazzino");
        assertThat(page("/gestionale/seriali/IMEI-1")).contains("Storia del pezzo", "Entrato");
        assertThat(page("/gestionale/articoli/WEB-TEL")).contains("Numeri di serie in magazzino (2)");

        // attributo nuovo dalle impostazioni, modello e varianti
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/attributi")).with(csrf())
                        .param("nome", "Gusto").param("valori", "Fragola = FRA\nLimone"))
                .andExpect(status().is3xxRedirection());
        assertThat(page("/gestionale/impostazioni")).contains("Gusto", "Fragola, Limone");
        mvc.perform(as("OWNER", post("/gestionale/articoli/nuovo")).with(csrf())
                        .param("itemCode", "GEL").param("itemName", "Gelato").param("stockItem", "true")
                        .param("hasVariants", "true").param("attributes[0].attribute", "Gusto"))
                .andExpect(status().is3xxRedirection());
        assertThat(page("/gestionale/articoli/GEL")).contains("Crea le varianti", "Fragola", "Limone");
        mvc.perform(as("STAFF", post("/gestionale/articoli/GEL/varianti")).with(csrf())
                        .param("valore", "Gusto|Fragola").param("valore", "Gusto|Limone"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("ok", "Create 2 varianti"));
        assertThat(page("/gestionale/articoli/GEL")).contains("Gelato - Fragola", "GEL-FRA", "GEL-LIMONE");
        assertThat(page("/gestionale/articoli/GEL-FRA")).contains("Variante di", "Gusto: Fragola");
        assertThat(page("/gestionale/articoli?filtro=modelli")).contains("Gelato", "modello · 2 varianti");
    }

    @Test
    void ilCommessoVedeSoloLAspettoENonAnnulla() throws Exception {
        String staffPage = mvc.perform(as("STAFF", get("/gestionale/impostazioni"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(staffPage).contains("Aspetto").doesNotContain("Magazzino predefinito");
        mvc.perform(as("STAFF", post("/gestionale/impostazioni/magazzini")).with(csrf()).param("nome", "X"))
                .andExpect(status().isForbidden());
        newItem("WEB-ANN", null);
        String location = mvc.perform(as("OWNER", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Receipt").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "WEB-ANN").param("rows[0].qty", "1").param("azione", "conferma"))
                .andReturn().getResponse().getRedirectedUrl();
        mvc.perform(as("STAFF", post(location + "/annulla")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(as("OWNER", post(location + "/annulla")).with(csrf())).andExpect(status().is3xxRedirection());
        assertThat(page(location)).contains("Annullato");
    }

    @Test
    void ilTemaEChiaroDiDefaultESiSceglieNelleImpostazioni() throws Exception {
        assertThat(page("/gestionale")).contains("<meta name=\"tema\" content=\"chiaro\">");

        var cookie = mvc.perform(as("STAFF", post("/gestionale/impostazioni/tema")).with(csrf()).param("tema", "scuro"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#aspetto"))
                .andReturn().getResponse().getHeader("Set-Cookie");
        assertThat(cookie).startsWith("gestionale_tema=scuro").contains("Path=/gestionale").contains("HttpOnly");

        String dark = mvc.perform(as("OWNER", get("/gestionale/giacenze"))
                        .cookie(new jakarta.servlet.http.Cookie("gestionale_tema", "scuro")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(dark).contains("<meta name=\"tema\" content=\"scuro\">");

        // un valore inventato nel cookie non rompe niente: torna chiaro
        String odd = mvc.perform(as("OWNER", get("/gestionale"))
                        .cookie(new jakarta.servlet.http.Cookie("gestionale_tema", "<script>")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(odd).contains("<meta name=\"tema\" content=\"chiaro\">");
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/tema")).with(csrf()).param("tema", "viola"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#aspetto"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Set-Cookie")).isNull());
    }

    @Test
    void senzaGettoneCsrfIModuliNonPassano() throws Exception {
        mvc.perform(as("OWNER", post("/gestionale/articoli/nuovo")).param("itemCode", "X").param("itemName", "X"))
                .andExpect(status().isForbidden());
    }

    @Test
    void leImpostazioniSiSalvano() throws Exception {
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/magazzini")).with(csrf())
                        .param("nome", "Retro").param("padre", "Tutti i magazzini"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#magazzini"));
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/gruppi")).with(csrf())
                        .param("nome", "Bevande").param("padre", "Tutti i gruppi"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#gruppi"));
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/marchi")).with(csrf()).param("nome", "Lavazza"))
                .andExpect(status().is3xxRedirection());
        String settings = page("/gestionale/impostazioni");
        assertThat(settings).contains("Retro", "Bevande", "Lavazza");
    }

    @Test
    void produzioneDalGestionale() throws Exception {
        newItem("WEB-MP", null);
        newItem("WEB-PRD", null);
        newItem("WEB-BLU", null);
        newItem("WEB-ROS", null);
        mvc.perform(as("STAFF", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Receipt").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "WEB-MP").param("rows[0].qty", "10").param("rows[0].rate", "2")
                        .param("rows[1].item", "WEB-BLU").param("rows[1].qty", "5").param("rows[1].rate", "1")
                        .param("azione", "conferma"))
                .andExpect(status().is3xxRedirection());

        // centro di lavoro: il commesso non lo crea
        mvc.perform(as("STAFF", post("/gestionale/centri-lavoro")).with(csrf()).param("codice", "banco").param("nome", "Banco"))
                .andExpect(status().isForbidden());
        mvc.perform(as("OWNER", post("/gestionale/centri-lavoro")).with(csrf())
                        .param("codice", "banco").param("nome", "Banco").param("reparto", "Laboratorio").param("costoOra", "60"))
                .andExpect(redirectedUrl("/gestionale/centri-lavoro"));
        assertThat(page("/gestionale/centri-lavoro")).contains("BANCO", "Laboratorio", "60,00 € all&#39;ora");

        // distinta con un'alternativa di colore e una fase, rilasciata subito
        String bom = mvc.perform(as("OWNER", post("/gestionale/distinte/nuova")).with(csrf())
                        .param("item", "WEB-PRD").param("quantity", "1")
                        .param("rows[0].itemCode", "WEB-MP").param("rows[0].qty", "2").param("rows[0].bomView", "All").param("rows[0].kind", "")
                        .param("rows[1].itemCode", "WEB-BLU").param("rows[1].qty", "1").param("rows[1].bomView", "All")
                        .param("rows[1].kind", "predefinita").param("rows[1].variantGroup", "colore")
                        .param("rows[2].itemCode", "WEB-ROS").param("rows[2].qty", "1").param("rows[2].bomView", "All")
                        .param("rows[2].kind", "alternativa").param("rows[2].variantGroup", "colore")
                        .param("rows[3].itemCode", "").param("rows[3].kind", "")
                        .param("operations[0].workstation", "BANCO").param("operations[0].timePerUnit", "6")
                        .param("parameters[0].code", "").param("constraints[0].ifItem", "")
                        .param("azione", "rilascia"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(bom).isEqualTo("/gestionale/distinte/BOM-WEB-PRD-001");
        assertThat(page(bom)).contains("Rilasciata", "Configurabile", "Alternativa «COLORE», predefinita", "Banco");
        assertThat(page(bom + "?scheda=esplosione")).contains("WEB-MP", "giorno 0");
        assertThat(page(bom + "?scheda=riepilogo")).contains("Da acquistare");
        assertThat(page(bom + "?scheda=costi")).contains("Materiali per categoria", "Al pezzo", "60,00 €/h");
        assertThat(page(bom + "?scheda=tempi")).contains("Laboratorio", "6 min");
        assertThat(page(bom + "?scheda=fabbisogni&qty=2")).contains("C'è tutto", "Registra la produzione");
        assertThat(page(bom + "?scheda=configuratore")).contains("Scegli la configurazione", "COLORE");
        assertThat(page(bom + "?scheda=configuratore&cfg=1")).contains("Risultato", "COLORE: WEB-BLU");
        assertThat(page(bom + "?scheda=configuratore&cfg=1&g_COLORE=" + UUID.randomUUID())).contains("ricarica");
        assertThat(page("/gestionale/articoli/WEB-PRD")).contains("Distinte di questo prodotto", "BOM-WEB-PRD-001");
        assertThat(page("/gestionale/articoli/WEB-MP")).contains("Dove finisce");

        // ordine in bozza, poi conferma e storno
        String wo = mvc.perform(as("STAFF", post(bom + "/produci")).with(csrf())
                        .param("qty", "2").param("magazzino", "Negozio").param("azione", "bozza"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(wo).startsWith("/gestionale/produzione/MFG-WO-");
        assertThat(page(wo)).contains("Bozza", "Conferma la produzione", "WEB-BLU");
        mvc.perform(as("STAFF", post(wo + "/conferma")).with(csrf())).andExpect(redirectedUrl(wo));
        assertThat(page(wo)).contains("Prodotto", "Materiali prelevati", "MAT-STE-");
        mvc.perform(as("STAFF", post(wo + "/storna")).with(csrf()).param("motivo", "prova"))
                .andExpect(status().isForbidden());
        mvc.perform(as("OWNER", post(wo + "/storna")).with(csrf()).param("motivo", "registrata per errore"))
                .andExpect(redirectedUrl(wo));
        assertThat(page(wo)).contains("Stornato", "registrata per errore");
        assertThat(page("/gestionale/produzione")).contains("WEB-PRD", "Stornato");
        mvc.perform(as("STAFF", get("/gestionale/produzione/nuovo?distinta=BOM-WEB-PRD-001")))
                .andExpect(redirectedUrl(bom + "?scheda=fabbisogni"));

        // piano dei fabbisogni
        String plan = mvc.perform(as("STAFF", post("/gestionale/piano")).with(csrf())
                        .param("articolo", "WEB-PRD").param("quantita", "5").param("netto", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(plan).contains("Da produrre", "Da acquistare", "WEB-MP");

        // altre pagine e impostazione del costo
        for (String url : List.of("/gestionale/distinte", "/gestionale/distinte?vista=livelli",
                "/gestionale/distinte?vista=uguali", "/gestionale/distinte?gruppo=-", "/gestionale/distinte/nuova",
                bom + "/modifica", "/gestionale/piano", "/gestionale/produzione?stato=Draft")) {
            assertThat(page(url)).as(url).contains("Bottega di prova", "Distinte base");
        }
        mvc.perform(as("OWNER", post(bom + "/nuova-versione")).with(csrf()))
                .andExpect(redirectedUrl("/gestionale/distinte/BOM-WEB-PRD-002/modifica"));
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/produzione")).with(csrf()).param("bomCostBasis", "Item Cost"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#produzione"));
        assertThat(page("/gestionale/impostazioni")).contains("Costo dei materiali nelle distinte");
    }
}
