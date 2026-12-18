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

    @Test
    void acquistiDalGestionale() throws Exception {
        newItem("ACQ-1", "8001234567898");
        newItem("ACQ-2", null);

        // fornitore dal modulo: la partita IVA sbagliata si rifiuta, poi si salva
        mvc.perform(as("STAFF", post("/gestionale/fornitori/nuovo")).with(csrf())
                        .param("supplierName", "Torrefazione Rossi").param("country", "IT").param("taxId", "12345678901"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("non valida")));
        String sup = mvc.perform(as("STAFF", post("/gestionale/fornitori/nuovo")).with(csrf())
                        .param("supplierName", "Torrefazione Rossi").param("country", "IT").param("taxId", "01234567897")
                        .param("city", "Milano").param("province", "mi").param("paymentDays", "30")
                        .param("paymentEndOfMonth", "true").param("leadTimeDays", "3"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(sup).startsWith("/gestionale/fornitori/FOR-");
        String code = sup.substring(sup.lastIndexOf('/') + 1);
        assertThat(page(sup)).contains("Torrefazione Rossi", "30 gg data fattura fine mese", "3 giorni");

        // condizioni d'acquisto dalla scheda articolo: confezione da 6 a 12 €
        mvc.perform(as("STAFF", post("/gestionale/articoli/ACQ-1/fornitori")).with(csrf())
                        .param("fornitore", code).param("unita", "Conf").param("prezzo", "12").param("codiceFornitore", "TR-77"))
                .andExpect(redirectedUrl("/gestionale/articoli/ACQ-1#fornitori"));
        assertThat(page("/gestionale/articoli/ACQ-1")).contains("Fornitori e acquisti", "Torrefazione Rossi", "TR-77", "abituale");

        // ordine: 2 confezioni al prezzo proposto, più un articolo letto dal codice a barre
        String order = mvc.perform(as("STAFF", post("/gestionale/ordini-fornitori/nuovo")).with(csrf())
                        .param("supplier", code)
                        .param("rows[0].item", "ACQ-1").param("rows[0].qty", "2")
                        .param("rows[1].item", "ACQ-2").param("rows[1].qty", "4").param("rows[1].rate", "1.5")
                        .param("rows[2].item", "")
                        .param("azione", "conferma"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(order).startsWith("/gestionale/ordini-fornitori/PUR-ORD-");
        String po = order.substring(order.lastIndexOf('/') + 1);
        assertThat(page(order)).contains("Da ricevere", "TR-77", "2 Conf", "12,00 €", "Ricevi la merce", "Stampa",
                "30,00 €", "36,60 €");
        assertThat(page("/gestionale/ordini-fornitori?vista=righe")).contains(po, "Da ricevere");

        // ricevimento dall'ordine: il modulo è già compilato, arriva una confezione sola
        String form = page("/gestionale/ricevimenti/nuovo?ordine=" + po);
        assertThat(form).contains(po + " · ordinati 2 Conf");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("name=\"rows\\[0\\]\\.orderItem\" value=\"([0-9a-f-]{36})\"").matcher(form);
        assertThat(m.find()).isTrue();
        java.util.regex.Matcher m2 = java.util.regex.Pattern
                .compile("name=\"rows\\[1\\]\\.orderItem\" value=\"([0-9a-f-]{36})\"").matcher(form);
        assertThat(m2.find()).isTrue();
        String receipt = mvc.perform(as("STAFF", post("/gestionale/ricevimenti/nuovo")).with(csrf())
                        .param("supplier", code).param("reference", "DDT 55")
                        .param("rows[0].item", "ACQ-1").param("rows[0].qty", "1").param("rows[0].uom", "Conf")
                        .param("rows[0].rate", "12").param("rows[0].orderItem", m.group(1))
                        .param("rows[1].item", "ACQ-2").param("rows[1].qty", "4").param("rows[1].rate", "1.5")
                        .param("rows[1].orderItem", m2.group(1))
                        .param("azione", "conferma"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(receipt).startsWith("/gestionale/ricevimenti/MAT-PRE-");
        assertThat(page(receipt)).contains("Confermato", "DDT 55", "MAT-STE-", "Reso al fornitore", "Registra la fattura");
        assertThat(page(order)).contains("Da ricevere");

        // reso di 2 pezzi di ACQ-2
        String body = page(receipt);
        java.util.regex.Matcher r = java.util.regex.Pattern.compile("name=\"(reso_[0-9a-f-]{36})\"").matcher(body);
        assertThat(r.find()).isTrue();
        String first = r.group(1);
        assertThat(r.find()).isTrue();
        String ret = mvc.perform(as("STAFF", post(receipt + "/reso")).with(csrf())
                        .param(first, "").param(r.group(1), "2").param("motivo", "confezioni rotte"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(ret).startsWith("/gestionale/ricevimenti/MAT-PRE-RET-");
        assertThat(page(ret)).contains("Reso ", "confezioni rotte");

        // la fattura è del titolare
        String receiptName = receipt.substring(receipt.lastIndexOf('/') + 1);
        mvc.perform(as("STAFF", get("/gestionale/fatture-fornitori/nuova?ricevimento=" + receiptName)))
                .andExpect(status().isForbidden());
        String invForm = page("/gestionale/fatture-fornitori/nuova?ricevimento=" + receiptName);
        assertThat(invForm).contains("ACQ-1", "ACQ-2");
        String inv = mvc.perform(as("OWNER", post("/gestionale/fatture-fornitori/nuova")).with(csrf())
                        .param("supplier", code).param("reference", "A/12").param("date", "2026-01-10")
                        .param("rows[0].item", "ACQ-1").param("rows[0].qty", "1").param("rows[0].uom", "Conf")
                        .param("rows[0].rate", "12.5").param("rows[0].vatRate", "22")
                        .param("rows[1].description", "Trasporto").param("rows[1].rate", "5").param("rows[1].vatRate", "22")
                        .param("azione", "registra"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(inv).startsWith("/gestionale/fatture-fornitori/ACC-PINV-");
        // 12,5 + 5 = 17,5 + IVA 3,85 = 21,35; 30 gg fine mese dal 10/1: 28/2
        assertThat(page(inv)).contains("Fattura n. A/12", "Scaduta", "21,35 €", "28/02/2026", "Riepilogo IVA",
                "Registra il pagamento");
        assertThat(page("/gestionale/scadenzario")).contains("Torrefazione Rossi", "21,35 €", "Scaduto");
        mvc.perform(as("OWNER", post(inv + "/pagamenti")).with(csrf()).param("importo", "21.35").param("modo", "Bonifico"))
                .andExpect(redirectedUrl(inv + "#pagamenti"));
        assertThat(page(inv)).contains("Pagata", "Bonifico");
        assertThat(page("/gestionale/scadenzario")).contains("Niente da pagare");

        // il commesso non vede fatture, scadenzario e analisi
        for (String url : List.of("/gestionale/fatture-fornitori", "/gestionale/scadenzario", "/gestionale/analisi-acquisti",
                inv)) {
            mvc.perform(as("STAFF", get(url))).andExpect(status().isForbidden());
        }

        // chiusura dell'ordine: quello che manca non è più atteso
        mvc.perform(as("STAFF", post(order + "/chiudi")).with(csrf())).andExpect(redirectedUrl(order));
        assertThat(page(order)).contains("Chiuso", "Riapri");

        // impostazioni degli acquisti
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/acquisti")).with(csrf())
                        .param("overReceiptAllowance", "5").param("defaultVatRate", "10"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#acquisti"));
        assertThat(page("/gestionale/impostazioni")).contains("Tolleranza sul ricevuto", "value=\"5\"", "value=\"10\"");
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/acquisti")).with(csrf())
                .param("overReceiptAllowance", "0").param("defaultVatRate", "22"));

        // proposte: dal piano dei fabbisogni all'ordine in bozza
        String props = mvc.perform(as("STAFF", post("/gestionale/proposte-ordine/piano")).with(csrf())
                        .param("rows[0].item", "ACQ-1").param("rows[0].qty", "8"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(props).contains("Torrefazione Rossi", "Crea gli ordini in bozza", "prezzo concordato con il fornitore");
        String created = mvc.perform(as("STAFF", post("/gestionale/proposte-ordine/crea")).with(csrf())
                        .param("rows[0].selected", "true").param("rows[0].item", "ACQ-1").param("rows[0].supplier", code)
                        .param("rows[0].qty", "2").param("rows[0].uom", "Conf").param("rows[0].warehouse", "Negozio"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(created).startsWith("/gestionale/ordini-fornitori/PUR-ORD-");
        assertThat(page(created)).contains("Bozza", "Creato dalle proposte d&#39;ordine");

        for (String url : List.of("/gestionale/fornitori", "/gestionale/fornitori?tutti=true", "/gestionale/fornitori/nuovo",
                sup + "/modifica", "/gestionale/ordini-fornitori", "/gestionale/ordini-fornitori?stato=late",
                "/gestionale/ordini-fornitori/nuovo", created + "/modifica", "/gestionale/ricevimenti",
                "/gestionale/ricevimenti?tipo=resi", "/gestionale/ricevimenti/nuovo", "/gestionale/fatture-fornitori",
                "/gestionale/fatture-fornitori?stato=paid", "/gestionale/fatture-fornitori/nuova", inv + "/modifica",
                "/gestionale/proposte-ordine", "/gestionale/analisi-acquisti?dal=2026-01-01")) {
            assertThat(page(url)).as(url).contains("Bottega di prova", "Ordini ai fornitori");
        }
        assertThat(page("/gestionale/analisi-acquisti?dal=2020-01-01&al=2030-12-31")).contains("Torrefazione Rossi", "ACQ-1");
    }

    /** Partita IVA italiana valida (cifra di controllo) diversa a ogni chiamata. */
    static String validVat() {
        String base = String.format("%010d", (long) (Math.random() * 9_000_000_000L) + 1_000_000_000L);
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            int d = base.charAt(i) - '0';
            if (i % 2 == 1) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
        }
        return base + (10 - sum % 10) % 10;
    }

    static String find(String body, String regex) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(body);
        assertThat(m.find()).as(regex).isTrue();
        return m.group(1);
    }

    @Test
    void venditeDalGestionale() throws Exception {
        newItem("VEN-1", null);
        mvc.perform(as("STAFF", post("/gestionale/movimenti/nuovo")).with(csrf())
                        .param("purpose", "Material Receipt").param("toWarehouse", "Negozio")
                        .param("rows[0].item", "VEN-1").param("rows[0].qty", "10").param("rows[0].rate", "2")
                        .param("azione", "conferma"))
                .andExpect(status().is3xxRedirection());

        // dati dell'azienda (solo il titolare): senza, le fatture non si emettono
        mvc.perform(as("STAFF", post("/gestionale/impostazioni/azienda")).with(csrf()).param("companyName", "X"))
                .andExpect(status().isForbidden());
        assertThat(page("/gestionale/fatture-clienti")).contains("mancano i dati dell&#39;azienda");
        mvc.perform(as("OWNER", post("/gestionale/impostazioni/azienda")).with(csrf())
                        .param("companyName", "Bottega di prova Srl").param("taxId", validVat()).param("taxRegime", "RF01")
                        .param("addressLine", "Via Roma 1").param("pincode", "20121").param("city", "Milano")
                        .param("province", "MI").param("country", "IT").param("iban", "IT60X0542811101000000123456"))
                .andExpect(redirectedUrl("/gestionale/impostazioni#azienda"));
        assertThat(page("/gestionale/impostazioni")).contains("Dati dell'azienda", "Bottega di prova Srl", "Tolleranza sul consegnato");

        // cliente dal modulo del commesso
        String cust = mvc.perform(as("STAFF", post("/gestionale/clienti/nuovo")).with(csrf())
                        .param("customerName", "Studio Verdi Snc").param("country", "IT").param("taxId", validVat())
                        .param("addressLine", "Via Dante 3").param("pincode", "24121").param("city", "Bergamo")
                        .param("province", "bg").param("sdiCode", "M5UXCR1").param("paymentDays", "30")
                        .param("paymentEndOfMonth", "true").param("paymentMode", "MP05").param("discountPct", "5"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(cust).startsWith("/gestionale/clienti/CLI-");
        String code = cust.substring(cust.lastIndexOf('/') + 1);
        assertThat(page(cust)).contains("Studio Verdi Snc", "M5UXCR1", "30 gg data fattura fine mese", "Nuovo ordine");

        // offerta accettata: diventa l'ordine in bozza
        String qtn = mvc.perform(as("STAFF", post("/gestionale/offerte/nuova")).with(csrf())
                        .param("customer", code).param("rows[0].item", "VEN-1").param("rows[0].qty", "6"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(qtn).startsWith("/gestionale/offerte/SAL-QTN-");
        // 6 × 3,50 = 21 − 5 % = 19,95 + IVA 22 % 4,39 = 24,34
        assertThat(page(qtn)).contains("Bozza", "19,95 €", "24,34 €", "Accettata: crea l'ordine");
        String order = mvc.perform(as("STAFF", post(qtn + "/ordine")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(order).startsWith("/gestionale/ordini-clienti/SAL-ORD-");
        mvc.perform(as("STAFF", post(order + "/conferma")).with(csrf())).andExpect(redirectedUrl(order));
        assertThat(page(order)).contains("Da consegnare", "Prepara il DDT", "24,34 €");
        assertThat(page("/gestionale/ordini-clienti?vista=righe")).contains(order.substring(order.lastIndexOf('/') + 1));
        assertThat(page("/gestionale/disponibilita")).contains("VEN-1");

        // DDT dall'ordine: se ne consegnano 4, con colli e vettore
        String ddtForm = mvc.perform(as("STAFF", post(order + "/ddt")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(ddtForm).startsWith("/gestionale/ddt/BOZZA-DDT-").endsWith("/modifica");
        String form = page(ddtForm);
        assertThat(form).contains("ordinati 6 Pz", "Trasporto");
        String soDetail = find(form, "name=\"rows\\[0\\]\\.soDetail\" value=\"([0-9a-f-]{36})\"");
        String ddt = mvc.perform(as("STAFF", post(ddtForm)).with(csrf())
                        .param("customer", code).param("transportReason", "Vendita").param("transportBy", "Vettore")
                        .param("carrier", "Corriere Espresso").param("packages", "2").param("grossWeight", "3.5")
                        .param("rows[0].item", "VEN-1").param("rows[0].qty", "4").param("rows[0].soDetail", soDetail)
                        .param("azione", "emetti"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(ddt).startsWith("/gestionale/ddt/DDT-");
        String ddtName = ddt.substring(ddt.lastIndexOf('/') + 1);
        assertThat(page(ddt)).contains("DDT n. " + ddtName, "Da fatturare", "Corriere Espresso", "Firma del vettore",
                "Reso del cliente", "MAT-STE-");
        assertThat(page(order)).contains(ddtName);

        // il commesso non vede fatture, crediti e analisi
        for (String url : List.of("/gestionale/fatture-clienti", "/gestionale/crediti", "/gestionale/analisi-vendite",
                "/gestionale/fatture-clienti/nuova")) {
            mvc.perform(as("STAFF", get(url))).andExpect(status().isForbidden());
        }

        // fattura differita dal DDT, emessa, file XML e incasso
        assertThat(page("/gestionale/fatture-clienti")).contains("DDT da fatturare", ddtName);
        // il mese proposto per la differita è quello del DDT, non il mese scorso
        assertThat(page("/gestionale/fatture-clienti")).contains("name=\"mese\" value=\"" + java.time.YearMonth.now() + "\"");
        String draft = mvc.perform(as("OWNER", post("/gestionale/fatture-clienti/da-ddt")).with(csrf()).param("ddt", ddtName))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(draft).startsWith("/gestionale/fatture-clienti/BOZZA-FT-");
        assertThat(page(draft)).contains("Fattura differita in bozza", "DDT " + ddtName);
        assertThat(page(draft + "/modifica")).contains("Fattura differita: le righe vengono dai DDT");
        String inv = mvc.perform(as("OWNER", post(draft + "/emetti")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(inv).startsWith("/gestionale/fatture-clienti/FT-");
        // 4 × 3,50 − 5 % = 13,30 + IVA 2,93 = 16,23
        assertThat(page(inv)).contains("Fattura differita n. ", "Da incassare", "16,23 €", "Scarica l'XML per lo SDI",
                "Registra l'incasso");
        String xml = mvc.perform(as("OWNER", get(inv + "/xml"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(xml).contains("FatturaElettronica", "TD24", "M5UXCR1", "DatiDDT");
        mvc.perform(as("OWNER", post(inv + "/incassi")).with(csrf()).param("importo", "16,23").param("modo", "Bonifico"))
                .andExpect(redirectedUrl(inv + "#incassi"));
        assertThat(page(inv)).contains("Incassata", "Bonifico");
        mvc.perform(as("OWNER", post(inv + "/inviata")).with(csrf())).andExpect(redirectedUrl(inv));
        assertThat(page(inv)).contains("inviata allo SDI il", "Nota di credito");
        String nc = mvc.perform(as("OWNER", post(inv + "/nota-credito")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(nc).startsWith("/gestionale/fatture-clienti/BOZZA-FT-").endsWith("/modifica");
        assertThat(page(nc)).contains("Nota di credito della fattura", "lascia solo le righe");
        mvc.perform(as("OWNER", post(nc.replace("/modifica", "/elimina"))).with(csrf()))
                .andExpect(redirectedUrl("/gestionale/fatture-clienti"));
        assertThat(page(ddt)).contains("Chiuso");
        assertThat(page("/gestionale/analisi-vendite?dal=2020-01-01&al=2030-12-31")).contains("Studio Verdi Snc", "13,30 €");

        // reso di 1 pezzo dal DDT
        String ret = mvc.perform(as("STAFF", post(ddt + "/reso")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(ret).startsWith("/gestionale/ddt/").endsWith("/modifica");
        String retForm = page(ret);
        assertThat(retForm).contains("Reso del cliente", "consegnati 4 Pz");
        String returnOf = find(retForm, "name=\"rows\\[0\\]\\.returnOf\" value=\"([0-9a-f-]{36})\"");
        String retDone = mvc.perform(as("STAFF", post(ret)).with(csrf())
                        .param("customer", code).param("rows[0].item", "VEN-1").param("rows[0].qty", "1")
                        .param("rows[0].returnOf", returnOf).param("azione", "emetti"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(page(retDone)).contains("Reso ", "Reso da");

        for (String url : List.of("/gestionale/clienti", "/gestionale/clienti?tutti=true", "/gestionale/clienti/nuovo",
                cust + "/modifica", "/gestionale/offerte", "/gestionale/offerte?stato=expired", "/gestionale/offerte/nuova",
                "/gestionale/ordini-clienti", "/gestionale/ordini-clienti?stato=late", "/gestionale/ordini-clienti/nuovo",
                "/gestionale/ddt", "/gestionale/ddt?stato=returns", "/gestionale/ddt/nuovo",
                "/gestionale/fatture-clienti?stato=unpaid", "/gestionale/fatture-clienti?tipo=TD04",
                "/gestionale/fatture-clienti/nuova", "/gestionale/crediti", "/gestionale/analisi-vendite")) {
            assertThat(page(url)).as(url).contains("Bottega di prova", "Ordini dei clienti");
        }
    }
}
