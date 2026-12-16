/*
 * Prove di distinta base e produzione. I casi e i numeri attesi vengono dalle prove
 * dell'MVP "SGA" (CostiTempiDistintaTest, CategorieDistintaTest, DistintaAvanzataTest),
 * più quelle degli ordini di produzione sul registro di magazzino.
 */
package it.appnegozi.shop.erp.manufacturing;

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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Distinta base e produzione con un PostgreSQL vero in Docker. */
@SpringBootTest(properties = {"AUTH_SERVICE_URL=http://localhost:1", "INTERNAL_API_KEY=test"})
@AutoConfigureMockMvc
class ManufacturingTest {

    static final UUID SHOP = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000002");
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
    static final String API = "/api/manage/erp";

    static {
        POSTGRES.start();
        try (var c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var s = c.createStatement()) {
            s.execute("create database tenant_produzione");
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

    @Autowired
    JsonMapper json;

    @MockitoBean
    TenantDirectory directory;

    static final String OWNER = TestTokens.token(SHOP, "produzione", "OWNER");
    static final String STAFF = TestTokens.token(SHOP, "produzione", "STAFF");

    /** Suffisso dei codici: le prove condividono il database. */
    String s;

    @BeforeEach
    void shop() {
        when(directory.datasourceOf(any())).thenReturn(new TenantDatasource(SHOP, "produzione",
                "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/tenant_produzione",
                POSTGRES.getUsername(), POSTGRES.getPassword()));
        s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    // =====================================================================
    // Costi e tempi (CostiTempiDistintaTest)
    // =====================================================================

    /**
     * Semilavorato S: 2 MP-A (10 €) e fase P1 (interna, 60 €/h, attrezzaggio 30', 6' al pezzo).
     * Prodotto F (lotto 10): 1 S, 1 MP-B (5 €), P2 (terzista 4 €/pezzo, 10') e P1 (3').
     */
    String[] costiTempiDati() throws Exception {
        String mpA = item("MPA", 10, null), mpB = item("MPB", 5, null);
        String sl = item("S", 0, null), f = item("F", 0, null);
        String p1 = workstation("P1" + s, "Officina", false, 60, 0);
        String p2 = workstation("P2" + s, "Terzisti", true, 0, 4);
        String bomS = bom(sl, 1, List.of(row(mpA, 2)), List.of(op(p1, 30, 6)));
        release(bomS);
        String bomF = bom(f, 10, List.of(row(sl, 1), row(mpB, 1)), List.of(op(p2, 0, 10), op(p1, 0, 3)));
        release(bomF);
        return new String[]{bomF, bomS, mpA, mpB, sl, f};
    }

    @Test
    void costiSulLottoEPerUnPezzo() throws Exception {
        String[] d = costiTempiDati();
        JsonNode c = getJson(API + "/boms/" + d[0] + "/costs");
        assertThat(c.at("/material_cost").asDouble()).isEqualTo(250.0);
        assertThat(c.at("/internal_labour").asDouble()).isEqualTo(120.0);
        assertThat(c.at("/external_labour").asDouble()).isEqualTo(40.0);
        assertThat(c.at("/labour_cost").asDouble()).isEqualTo(160.0);
        assertThat(c.at("/total_cost").asDouble()).isEqualTo(410.0);
        assertThat(c.at("/unit_cost").asDouble()).isEqualTo(41.0);
        assertThat(c.at("/materials/0/item_code").asText()).isEqualTo(d[2]);
        assertThat(c.at("/materials/0/qty").asDouble()).isEqualTo(20.0);
        assertThat(c.at("/labour/0/item_code").asText()).isEqualTo(d[4]);
        assertThat(c.at("/labour/0/level").asInt()).isEqualTo(1);
        assertThat(c.at("/labour/0/cost").asDouble()).isEqualTo(90.0);
        assertThat(c.at("/labour/1/cost").asDouble()).isEqualTo(40.0);   // F/P2
        assertThat(c.at("/labour/2/cost").asDouble()).isEqualTo(30.0);   // F/P1

        // un pezzo solo: tutto l'attrezzaggio su quel pezzo
        assertThat(getJson(API + "/boms/" + d[0] + "/costs?qty=1").at("/unit_cost").asDouble()).isEqualTo(68.0);
    }

    @Test
    void tempiPerRepartoECostoStandard() throws Exception {
        String[] d = costiTempiDati();
        JsonNode t = getJson(API + "/boms/" + d[0] + "/times");
        assertThat(t.at("/setup_minutes").asDouble()).isEqualTo(30.0);
        assertThat(t.at("/run_minutes").asDouble()).isEqualTo(190.0);
        assertThat(t.at("/total_minutes").asDouble()).isEqualTo(220.0);
        assertThat(t.at("/minutes_per_piece").asDouble()).isEqualTo(22.0);
        assertThat(t.at("/departments/0/department").asText()).isEqualTo("Officina");
        assertThat(t.at("/departments/0/total_minutes").asDouble()).isEqualTo(120.0);
        assertThat(t.at("/departments/1/total_minutes").asDouble()).isEqualTo(100.0);

        JsonNode detail = getJson(API + "/boms/" + d[0]);
        assertThat(detail.at("/standard_cost").asDouble()).isEqualTo(41.0);
        assertThat(detail.at("/material_cost_per_unit").asDouble()).isEqualTo(25.0);
        assertThat(detail.at("/labour_cost_per_unit").asDouble()).isEqualTo(16.0);
        assertThat(detail.at("/minutes_per_unit").asDouble()).isEqualTo(22.0);
        assertThat(detail.at("/bom/operations/0/workstation").asText()).isEqualTo("P2" + s);

        JsonNode x = getJson(API + "/boms/" + d[0] + "/explosion?qty=10");
        assertThat(x.at("/root/unit_cost").asDouble()).isEqualTo(41.0);
        assertThat(x.at("/root/total_cost").asDouble()).isEqualTo(410.0);
        assertThat(x.at("/root/own_labour_cost").asDouble()).isEqualTo(70.0);
        assertThat(x.at("/root/own_minutes").asDouble()).isEqualTo(130.0);
        assertThat(x.at("/root/children/0/unit_cost").asDouble()).isEqualTo(29.0);
        assertThat(x.at("/root/children/0/own_minutes").asDouble()).isEqualTo(90.0);

        assertError(as(STAFF, get(API + "/boms/" + d[0] + "/explosion?qty=0")), "maggiore di zero");
    }

    @Test
    void scartoEConfezioneSullaRiga() throws Exception {
        String cf = item("CF", 1, Map.of("uoms", List.of(Map.of("uom", "Conf", "conversion_factor", 12))));
        String p = item("PSC", 0, null);
        Map<String, Object> r = row(cf, 2);
        r.put("uom", "Conf");
        r.put("scrap_pct", 5);
        String b = bom(p, 1, List.of(r), List.of());
        JsonNode x = getJson(API + "/boms/" + b + "/explosion?qty=1");
        assertThat(x.at("/root/children/0/per_parent").asDouble()).isEqualTo(25.2);
        assertThat(getJson(API + "/boms/" + b).at("/bom/items/0/conversion_factor").asDouble()).isEqualTo(12.0);
    }

    @Test
    void versioniRilasciataObsoletaEBozza() throws Exception {
        String a = item("VA", 1, null), p = item("VP", 0, null);
        String v1 = bom(p, 1, List.of(row(a, 1)), List.of());
        assertThat(v1).isEqualTo("BOM-" + p + "-001");
        release(v1);
        assertError(as(OWNER, put(API + "/boms/" + v1).contentType(MediaType.APPLICATION_JSON)
                .content(bomJson(p, 1, List.of(row(a, 2)), List.of()))), "nuova versione");
        assertError(as(OWNER, delete(API + "/boms/" + v1)), "storico");

        String v2 = read(as(OWNER, post(API + "/boms/" + v1 + "/new-version")).andExpect(status().isCreated()))
                .at("/bom/name").asText();
        assertThat(v2).isEqualTo("BOM-" + p + "-002");
        assertThat(getJson(API + "/boms/" + v2).at("/bom/items/0/item_code").asText()).isEqualTo(a);
        release(v2);
        assertThat(getJson(API + "/boms/" + v1).at("/bom/status").asText()).isEqualTo("Obsolete");
        assertThat(getJson(API + "/boms/" + v2).at("/bom/status").asText()).isEqualTo("Released");

        // il commesso non modifica le distinte
        as(STAFF, post(API + "/boms/" + v2 + "/obsolete")).andExpect(status().isForbidden());
    }

    @Test
    void cicliRifiutati() throws Exception {
        String a = item("CA", 1, null), b = item("CB", 1, null);
        assertError(as(OWNER, post(API + "/boms").contentType(MediaType.APPLICATION_JSON)
                .content(bomJson(a, 1, List.of(row(a, 1)), List.of()))), "componente di sé stesso");
        release(bom(a, 1, List.of(row(b, 1)), List.of()));
        assertError(as(OWNER, post(API + "/boms").contentType(MediaType.APPLICATION_JSON)
                .content(bomJson(b, 1, List.of(row(a, 1)), List.of()))), "Riferimento circolare");
    }

    // =====================================================================
    // Categorie (CategorieDistintaTest): i gruppi di articoli
    // =====================================================================

    @Test
    void costiPerMacrocategoriaECategoria() throws Exception {
        String mp = group("Materie prime " + s, null, true);
        String legno = group("Legno " + s, mp, false);
        String ferr = group("Ferramenta " + s, mp, false);
        String fin = group("Finiture " + s, null, false);
        String tavola = item("TAVOLA", 60, Map.of("item_group", legno));
        String vite = item("VITE", 10, Map.of("item_group", ferr));
        String vernice = item("VERNICE", 20, Map.of("item_group", fin));
        String etichetta = item("ETICHETTA", 10, Map.of("item_group", "Tutti i gruppi"));
        String pf = group("Prodotti finiti " + s, null, true);
        String tavoli = group("Tavoli " + s, pf, false);
        String tavolo = item("TAVOLO", 0, Map.of("item_group", tavoli));
        String b = bom(tavolo, 1, List.of(row(tavola, 1), row(vite, 1), row(vernice, 1), row(etichetta, 1)), List.of());

        JsonNode cats = getJson(API + "/boms/" + b + "/costs?qty=1").at("/by_category");
        assertThat(cats.size()).isEqualTo(3);
        assertThat(cats.at("/0/code").asText()).isEqualTo(mp);
        assertThat(cats.at("/0/cost").asDouble()).isEqualTo(70.0);
        assertThat(cats.at("/0/percent").asDouble()).isEqualTo(70.0);
        assertThat(cats.at("/0/materials").asInt()).isEqualTo(2);
        assertThat(cats.at("/0/details/0/description").asText()).isEqualTo(mp + " › " + legno);
        assertThat(cats.at("/0/details/0/percent").asDouble()).isEqualTo(60.0);
        assertThat(cats.at("/0/details/1/description").asText()).isEqualTo(mp + " › " + ferr);
        assertThat(cats.at("/1/code").asText()).isEqualTo(fin);
        assertThat(cats.at("/2/description").asText()).isEqualTo("Senza categoria");
        assertThat(cats.at("/2/code").isNull()).isTrue();
        assertThat(cats.at("/2/percent").asDouble()).isEqualTo(10.0);
        assertThat(cats.at("/2/details").size()).isZero();

        // filtro per ramo: la macro include le sottocategorie
        JsonNode list = read(as(STAFF, get(API + "/boms").param("group", pf)).andExpect(status().isOk()));
        assertThat(list.size()).isEqualTo(1);
        assertThat(list.at("/0/item").asText()).isEqualTo(tavolo);
        assertThat(list.at("/0/category").asText()).isEqualTo(pf + " › " + tavoli);
        assertThat(list.at("/0/macro_category").asText()).isEqualTo(pf);
        assertThat(read(as(STAFF, get(API + "/boms").param("group", mp))).size()).isZero();
    }

    @Test
    void gruppiAlMassimoCinqueLivelli() throws Exception {
        String g = null;
        for (int i = 1; i <= 5; i++) g = group("L" + i + " " + s, g, true);
        String last = g;
        assertError(as(OWNER, post(API + "/item-groups").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", "L6 " + s, "parent_item_group", last, "is_group", false)))),
                "5 livelli");
    }

    // =====================================================================
    // Configuratore (DistintaAvanzataTest, l'auto)
    // =====================================================================

    record Car(String bom, Map<String, String> rows, String telaio, String blu, String rosso, String m1200,
               String m2000, String tetto, String cavo) {
    }

    Car car() throws Exception {
        String telaio = item("TELAIO", 1000, null), blu = item("BLU", 100, null), rosso = item("ROSSO", 120, null);
        String m1200 = item("M1200", 2000, null), m2000 = item("M2000", 3000, null), tetto = item("TETTO", 500, null);
        String cavo = item("CAVO", 2, null);
        String auto = item("AUTO", 0, null);
        Map<String, Object> rBlu = row(blu, 1), rRosso = row(rosso, 1), r1200 = row(m1200, 1), r2000 = row(m2000, 1);
        rBlu.put("variant_group", "colore");
        rBlu.put("is_default", true);
        rRosso.put("variant_group", "colore");
        r1200.put("variant_group", "motore");
        r1200.put("is_default", true);
        r2000.put("variant_group", "motore");
        Map<String, Object> rTetto = row(tetto, 1);
        rTetto.put("is_optional", true);
        Map<String, Object> rCavo = row(cavo, 2);
        rCavo.put("parameter", "l");
        Map<String, Object> body = bomBody(auto, 1, List.of(row(telaio, 1), rBlu, rRosso, r1200, r2000, rTetto, rCavo),
                List.of());
        body.put("parameters", List.of(Map.of("code", "L", "description", "Lunghezza", "uom", "m",
                "min_value", 1, "max_value", 5, "default_value", 2)));
        body.put("constraints", List.of(
                Map.of("constraint_type", "Excludes", "if_item", rosso, "then_item", m2000),
                Map.of("constraint_type", "Requires", "if_item", m2000, "then_item", tetto)));
        String b = read(as(OWNER, post(API + "/boms").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated())).at("/bom/name").asText();
        release(b);
        Map<String, String> rows = new HashMap<>();
        for (JsonNode r : getJson(API + "/boms/" + b).at("/bom/items")) rows.put(r.at("/item_code").asText(), r.at("/name").asText());
        return new Car(b, rows, telaio, blu, rosso, m1200, m2000, tetto, cavo);
    }

    @Test
    void configuratorePredefinitiEScelte() throws Exception {
        Car c = car();
        JsonNode def = getJson(API + "/boms/" + c.bom() + "/configure");
        List<String> codes = childCodes(def.at("/explosion/root"));
        assertThat(codes).containsExactly(c.telaio(), c.blu(), c.m1200(), c.cavo());
        assertThat(childQty(def.at("/explosion/root"), c.cavo())).isEqualTo(4.0);
        assertThat(def.at("/configuration").asText()).contains("COLORE: " + c.blu()).contains("L = 2 M");

        // 2000 cc con L = 3: il tetto arriva dal vincolo, il cavo diventa 6
        JsonNode big = getJson(API + "/boms/" + c.bom() + "/configure?chosen=" + c.rows().get(c.m2000()) + "&params=L:3");
        assertThat(childCodes(big.at("/explosion/root"))).contains(c.tetto(), c.m2000()).doesNotContain(c.m1200());
        assertThat(childQty(big.at("/explosion/root"), c.cavo())).isEqualTo(6.0);

        assertError(as(STAFF, get(API + "/boms/" + c.bom() + "/configure?chosen=" + c.rows().get(c.rosso()) + ","
                + c.rows().get(c.m2000()))), c.rosso() + " esclude " + c.m2000());
        assertError(as(STAFF, get(API + "/boms/" + c.bom() + "/configure?chosen=" + c.rows().get(c.m2000())
                + "&excluded=" + c.rows().get(c.tetto()))), "richiede " + c.tetto());
        assertError(as(STAFF, get(API + "/boms/" + c.bom() + "/configure?params=L:6")), "al massimo 5");
        assertError(as(STAFF, get(API + "/boms/" + c.bom() + "/configure?chosen=" + c.rows().get(c.blu()) + ","
                + c.rows().get(c.rosso()))), "una sola alternativa");
        assertError(as(STAFF, get(API + "/boms/" + c.bom() + "/configure?chosen=" + UUID.randomUUID())), "ricarica");

        JsonNode q = getJson(API + "/boms/" + c.bom() + "/questionnaire");
        assertThat(q.at("/groups").size()).isEqualTo(2);
        assertThat(q.at("/optional/0/item_code").asText()).isEqualTo(c.tetto());
        assertThat(q.at("/parameters/0/code").asText()).isEqualTo("L");
        assertThat(q.at("/constraints").size()).isEqualTo(2);
    }

    @Test
    void ordineConfiguratoSalvaLeScelte() throws Exception {
        Car c = car();
        String encoded = getJson(API + "/boms/" + c.bom() + "/configure?chosen=" + c.rows().get(c.m2000()) + "&params=L:3")
                .at("/encoded").asText();
        JsonNode wo = createWorkOrder(c.bom(), 1, encoded);
        assertThat(wo.at("/configuration_description").asText()).contains("MOTORE: " + c.m2000()).contains("con " + c.tetto());
        List<String> items = StreamSupport.stream(wo.at("/items").spliterator(), false)
                .map(i -> i.at("/item_code").asText()).toList();
        assertThat(items).contains(c.tetto(), c.m2000());
        assertThat(Configuration.decode(encoded).parameters()).containsEntry("L", 3.0);
        assertThat(Configuration.decode(encoded).encode()).isEqualTo(encoded);
    }

    // =====================================================================
    // Fantasma, viste, uguali
    // =====================================================================

    @Test
    void fantasmaSiAttraversa() throws Exception {
        String mp = item("FMP", 1, null), vite = item("FVITE", 1, null);
        String sl = item("FSL", 0, Map.of("is_stock_item", false));
        String kit = item("FKIT", 0, null);
        String ws = workstation("FW" + s, "Montaggio", false, 60, 0);
        release(bom(sl, 1, List.of(row(mp, 2), row(vite, 1)), List.of(op(ws, 0, 1))));
        String b = bom(kit, 1, List.of(row(sl, 1)), List.of());
        release(b);
        JsonNode wo = createWorkOrder(b, 10, null);
        assertThat(wo.at("/items/0/item_code").asText()).isEqualTo(mp);
        assertThat(wo.at("/items/0/required_qty").asDouble()).isEqualTo(20.0);
        assertThat(wo.at("/items/1/item_code").asText()).isEqualTo(vite);
        assertThat(wo.at("/items").size()).isEqualTo(2);
        JsonNode x = getJson(API + "/boms/" + b + "/explosion?qty=10");
        assertThat(x.at("/root/children/0/phantom").asBoolean()).isTrue();
        assertThat(x.at("/labour_cost").asDouble()).isEqualTo(10.0);
    }

    @Test
    void vistaTecnicaEDiProduzione() throws Exception {
        String motore = item("MOT", 1, Map.of("lead_time_days", 20)), gruppo = item("GRU", 1, Map.of("lead_time_days", 23));
        String cambio = item("CAM", 1, Map.of("lead_time_days", 5));
        String p = item("VPRO", 0, Map.of("lead_time_days", 2));
        Map<String, Object> rm = row(motore, 1), rg = row(gruppo, 1);
        rm.put("bom_view", "Production");
        rg.put("bom_view", "Technical");
        String b = bom(p, 1, List.of(rm, rg, row(cambio, 1)), List.of());
        release(b);
        JsonNode prod = getJson(API + "/boms/" + b + "/explosion?view=Production");
        assertThat(childCodes(prod.at("/root"))).containsExactly(motore, cambio);
        assertThat(prod.at("/cumulative_lead_time").asInt()).isEqualTo(22);
        JsonNode tech = getJson(API + "/boms/" + b + "/explosion?view=Technical");
        assertThat(childCodes(tech.at("/root"))).containsExactly(gruppo, cambio);
        assertThat(tech.at("/cumulative_lead_time").asInt()).isEqualTo(25);
    }

    @Test
    void distinteUguali() throws Exception {
        String a = item("DA", 1, null), b = item("DB", 1, null);
        String x = item("DX", 0, null), y = item("DY", 0, null), z = item("DZ", 0, null);
        release(bom(x, 1, List.of(row(a, 1), row(b, 2)), List.of()));
        release(bom(y, 1, List.of(row(b, 2), row(a, 1)), List.of()));
        release(bom(z, 1, List.of(row(a, 1), row(b, 3)), List.of()));
        JsonNode groups = getJson(API + "/boms/duplicates");
        List<List<String>> found = new ArrayList<>();
        for (JsonNode g : groups) {
            found.add(StreamSupport.stream(g.at("/boms").spliterator(), false).map(n -> n.at("/item").asText()).toList());
        }
        assertThat(found).contains(List.of(x, y));
        assertThat(found.stream().flatMap(List::stream)).doesNotContain(z);
    }

    // =====================================================================
    // Struttura: livelli, implosione, prima di eliminare
    // =====================================================================

    @Test
    void livelliImplosioneEdEliminazione() throws Exception {
        String c = item("LC", 1, null), m = item("LM", 0, null), t = item("LT", 0, null);
        release(bom(m, 1, List.of(row(c, 2)), List.of()));
        release(bom(t, 1, List.of(row(m, 1), row(c, 1)), List.of()));

        Map<String, Integer> levels = new HashMap<>();
        for (JsonNode l : getJson(API + "/boms/low-level-codes")) levels.put(l.at("/item_code").asText(), l.at("/level").asInt());
        assertThat(levels).containsEntry(t, 0).containsEntry(m, 1).containsEntry(c, 2);

        JsonNode up = getJson(API + "/boms/implosion/" + c);
        assertThat(up.at("/0/item_code").asText()).isEqualTo(m);
        assertThat(up.at("/0/qty_per_unit").asDouble()).isEqualTo(2.0);
        assertThat(up.at("/1/item_code").asText()).isEqualTo(t);
        assertThat(up.at("/1/qty_per_unit").asDouble()).isEqualTo(3.0);   // 1 diretto + 2 dentro M
        assertThat(up.at("/1/direct").asBoolean()).isTrue();

        JsonNode del = getJson(API + "/boms/deletion-analysis/" + t);
        Map<String, Double> exclusive = new HashMap<>();
        for (JsonNode e : del.at("/exclusive")) exclusive.put(e.at("/item_code").asText(), e.at("/qty").asDouble());
        assertThat(exclusive).containsEntry(m, 1.0).containsEntry(c, 3.0);
        assertThat(getJson(API + "/boms/where-used/" + c).size()).isEqualTo(2);
    }

    // =====================================================================
    // Piano dei fabbisogni
    // =====================================================================

    @Test
    void pianoConLottoESemilavorati() throws Exception {
        String farina = item("FAR", 1, null), carne = item("CAR", 1, null);
        String pane = item("PAN", 0, Map.of("min_order_qty", 50));
        String h = item("HAM", 0, null);
        release(bom(pane, 1, List.of(row(farina, 1)), List.of()));
        release(bom(h, 1, List.of(row(pane, 1), row(carne, 2)), List.of()));
        receipt(h, 4, 10);

        Map<String, JsonNode> plan = plan(List.of(Map.of("item_code", h, "qty", 10)), true);
        assertThat(plan.get(h).at("/net").asDouble()).isEqualTo(6.0);
        assertThat(plan.get(h).at("/action").asText()).isEqualTo("PRODURRE");
        assertThat(plan.get(pane).at("/gross").asDouble()).isEqualTo(6.0);
        assertThat(plan.get(pane).at("/suggested_order").asDouble()).isEqualTo(50.0);   // arrotondato al lotto
        assertThat(plan.get(farina).at("/gross").asDouble()).isEqualTo(50.0);
        assertThat(plan.get(farina).at("/action").asText()).isEqualTo("ACQUISTARE");
        assertThat(plan.get(carne).at("/gross").asDouble()).isEqualTo(12.0);

        Map<String, JsonNode> gross = plan(List.of(Map.of("item_code", h, "qty", 10)), false);
        assertThat(gross.get(carne).at("/gross").asDouble()).isEqualTo(20.0);
    }

    @Test
    void pianoDiFamigliaConCoefficienti() throws Exception {
        String a = item("FA", 1, null);
        String sub = item("SUB", 0, Map.of("is_stock_item", false, "is_planning_item", true));
        String fam = item("FAM", 0, Map.of("is_stock_item", false, "is_planning_item", true));
        release(bom(sub, 1, List.of(row(a, 0.45)), List.of()));
        release(bom(fam, 1, List.of(row(sub, 0.25)), List.of()));
        Map<String, JsonNode> plan = plan(List.of(Map.of("item_code", fam, "qty", 200000)), true);
        assertThat(plan.get(sub).at("/gross").asDouble()).isEqualTo(50000.0);
        assertThat(plan.get(sub).at("/action").asText()).isEqualTo("PIANIFICAZIONE");
        assertThat(plan.get(sub).at("/stock").isNull()).isTrue();
        assertThat(plan.get(a).at("/gross").asDouble()).isEqualTo(22500.0);

        // una famiglia non si produce
        assertError(as(STAFF, post(API + "/work-orders").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("bom", "BOM-" + fam + "-001", "qty", 1)))), "codice fittizio");
    }

    // =====================================================================
    // Ordini di produzione
    // =====================================================================

    @Test
    void ordineImpegnaConfermaEStorna() throws Exception {
        String a = item("OA", 5, null), b = item("OB", 8, null), prd = item("OPRD", 0, null);
        String ws = workstation("OW" + s, "Assemblaggio", false, 60, 0);
        String bom = bom(prd, 1, List.of(row(a, 2), row(b, 1)), List.of(op(ws, 0, 30)));
        release(bom);
        receipt(a, 10, 5);
        receipt(b, 5, 8);

        JsonNode wo = createWorkOrder(bom, 2, null);
        String name = wo.at("/name").asText();
        assertThat(name).startsWith("MFG-WO-");
        assertThat(wo.at("/status").asText()).isEqualTo("Draft");
        assertThat(wo.at("/standard_cost").asDouble()).isEqualTo(2 * 5 + 8 + 30.0);   // 48
        assertThat(binColumn(a, "reserved_qty_for_production")).isEqualTo(4.0);
        assertThat(binColumn(a, "projected_qty")).isEqualTo(6.0);
        assertThat(binColumn(prd, "planned_qty")).isEqualTo(2.0);

        // uno scarto: si consumano 5 pezzi di A invece di 4
        String rowA = wo.at("/items/0/name").asText();
        Map<String, Object> update = new LinkedHashMap<>();
        update.put("qty", 2);
        update.put("warehouse", "Negozio");
        update.put("items", List.of(Map.of("name", rowA, "consumed_qty", 5, "remarks", "un pezzo rotto")));
        wo = read(as(STAFF, put(API + "/work-orders/" + name).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(update))).andExpect(status().isOk()));
        assertThat(wo.at("/items/0/consumed_qty").asDouble()).isEqualTo(5.0);
        assertThat(binColumn(a, "reserved_qty_for_production")).isEqualTo(5.0);

        wo = read(as(STAFF, post(API + "/work-orders/" + name + "/confirm")).andExpect(status().isOk()));
        assertThat(wo.at("/status").asText()).isEqualTo("Completed");
        assertThat(wo.at("/material_cost").asDouble()).isEqualTo(5 * 5 + 2 * 8.0);   // 41
        assertThat(wo.at("/operating_cost").asDouble()).isEqualTo(60.0);             // 2 × 30' a 60 €/h
        assertThat(wo.at("/unit_cost").asDouble()).isEqualTo(50.5);                  // (41 + 60) / 2
        assertThat(stock(prd)).isEqualTo(2.0);
        assertThat(stockValue(prd)).isCloseTo(101.0, within(1e-6));
        assertThat(stock(a)).isEqualTo(5.0);
        assertThat(binColumn(a, "reserved_qty_for_production")).isZero();
        assertThat(binColumn(prd, "planned_qty")).isZero();

        String entry = wo.at("/stock_entry").asText();
        JsonNode se = getJson(API + "/stock-entries/" + entry);
        assertThat(se.at("/purpose").asText()).isEqualTo("Manufacture");
        assertError(as(OWNER, post(API + "/stock-entries/" + entry + "/cancel")), "ordine di produzione");

        as(STAFF, post(API + "/work-orders/" + name + "/reverse").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"prova\"}")).andExpect(status().isForbidden());
        assertError(as(OWNER, post(API + "/work-orders/" + name + "/reverse").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"\"}")), "motivo");
        wo = read(as(OWNER, post(API + "/work-orders/" + name + "/reverse").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"prodotto per errore\"}")).andExpect(status().isOk()));
        assertThat(wo.at("/status").asText()).isEqualTo("Reversed");
        assertThat(stock(prd)).isZero();
        assertThat(stock(a)).isEqualTo(10.0);
        assertError(as(OWNER, delete(API + "/work-orders/" + name)), "bozza");
    }

    @Test
    void merceInsufficienteNienteSiMuove() throws Exception {
        String a = item("NA", 5, null), prd = item("NPRD", 0, null);
        String bom = bom(prd, 1, List.of(row(a, 3)), List.of());
        release(bom);
        receipt(a, 2, 5);
        String name = createWorkOrder(bom, 1, null).at("/name").asText();
        as(STAFF, post(API + "/work-orders/" + name + "/confirm")).andExpect(status().is4xxClientError());
        assertThat(getJson(API + "/work-orders/" + name).at("/status").asText()).isEqualTo("Draft");
        assertThat(stock(a)).isEqualTo(2.0);
        assertThat(stock(prd)).isZero();
    }

    @Test
    void produzioneVeloceConLottoAutomatico() throws Exception {
        String a = item("QA", 4, null);
        String prd = item("QPRD", 0, Map.of("has_batch_no", true, "create_new_batch", true));
        String bom = bom(prd, 1, List.of(row(a, 1)), List.of());
        release(bom);
        receipt(a, 3, 4);
        JsonNode wo = read(as(STAFF, post(API + "/boms/" + bom + "/produce").contentType(MediaType.APPLICATION_JSON)
                .content("{\"qty\":3}")).andExpect(status().isCreated()));
        assertThat(wo.at("/status").asText()).isEqualTo("Completed");
        assertThat(wo.at("/unit_cost").asDouble()).isEqualTo(4.0);
        JsonNode se = getJson(API + "/stock-entries/" + wo.at("/stock_entry").asText());
        JsonNode finished = StreamSupport.stream(se.at("/items").spliterator(), false)
                .filter(i -> i.at("/item_code").asText().equals(prd)).findFirst().orElseThrow();
        assertThat(finished.at("/batch_no").asText()).isNotBlank();
        assertThat(finished.at("/valuation_rate").asDouble()).isEqualTo(4.0);
        assertThat(stock(prd)).isEqualTo(3.0);
    }

    @Test
    void siProduceSoloDallaVersioneRilasciata() throws Exception {
        String a = item("RA", 1, null), prd = item("RPRD", 0, null);
        String bom = bom(prd, 1, List.of(row(a, 1)), List.of());
        assertError(as(STAFF, post(API + "/work-orders").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("bom", bom, "qty", 1)))), "rilasciata");
    }

    // =====================================================================
    // aiuti
    // =====================================================================

    String item(String prefix, double cost, Map<String, Object> extra) throws Exception {
        String code = prefix + "-" + s;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item_code", code);
        body.put("item_name", "Articolo " + code);
        body.put("valuation_rate", cost);
        if (extra != null) body.putAll(extra);
        as(OWNER, post(API + "/items").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated());
        return code;
    }

    String group(String name, String parent, boolean isGroup) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        if (parent != null) body.put("parent_item_group", parent);
        body.put("is_group", isGroup);
        as(OWNER, post(API + "/item-groups").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated());
        return name;
    }

    String workstation(String code, String department, boolean external, double hourRate, double pieceRate)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", code);
        body.put("workstation_name", "Centro " + code);
        body.put("department", department);
        body.put("is_external", external);
        body.put("hour_rate", hourRate);
        body.put("piece_rate", pieceRate);
        as(OWNER, post(API + "/workstations").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated());
        return code.toUpperCase();
    }

    static Map<String, Object> row(String item, double qty) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("item_code", item);
        r.put("qty", qty);
        return r;
    }

    static Map<String, Object> op(String workstation, double setup, double perUnit) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("workstation", workstation);
        o.put("setup_time", setup);
        o.put("time_per_unit", perUnit);
        return o;
    }

    Map<String, Object> bomBody(String item, double quantity, List<Map<String, Object>> rows,
                                List<Map<String, Object>> ops) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item", item);
        body.put("quantity", quantity);
        body.put("items", rows);
        body.put("operations", ops);
        return body;
    }

    String bomJson(String item, double quantity, List<Map<String, Object>> rows, List<Map<String, Object>> ops) {
        return json.writeValueAsString(bomBody(item, quantity, rows, ops));
    }

    String bom(String item, double quantity, List<Map<String, Object>> rows, List<Map<String, Object>> ops)
            throws Exception {
        return read(as(OWNER, post(API + "/boms").contentType(MediaType.APPLICATION_JSON)
                .content(bomJson(item, quantity, rows, ops))).andExpect(status().isCreated())).at("/bom/name").asText();
    }

    void release(String bom) throws Exception {
        as(OWNER, post(API + "/boms/" + bom + "/release")).andExpect(status().isOk());
    }

    JsonNode createWorkOrder(String bom, double qty, String configuration) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("bom", bom);
        body.put("qty", qty);
        body.put("warehouse", "Negozio");
        if (configuration != null) body.put("configuration", configuration);
        return read(as(STAFF, post(API + "/work-orders").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated()));
    }

    void receipt(String item, double qty, double rate) throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("item_code", item);
        row.put("qty", qty);
        row.put("basic_rate", rate);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("purpose", "Material Receipt");
        body.put("to_warehouse", "Negozio");
        body.put("items", List.of(row));
        as(STAFF, post(API + "/stock-entries?submit=true").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated());
    }

    Map<String, JsonNode> plan(List<Map<String, Object>> demand, boolean net) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("demand", demand);
        body.put("net", net);
        Map<String, JsonNode> out = new HashMap<>();
        for (JsonNode l : read(as(STAFF, post(API + "/boms/plan").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isOk()))) {
            out.put(l.at("/item_code").asText(), l);
        }
        return out;
    }

    static List<String> childCodes(JsonNode node) {
        return StreamSupport.stream(node.at("/children").spliterator(), false).map(n -> n.at("/item_code").asText()).toList();
    }

    static double childQty(JsonNode node, String code) {
        return StreamSupport.stream(node.at("/children").spliterator(), false)
                .filter(n -> n.at("/item_code").asText().equals(code)).findFirst().orElseThrow()
                .at("/per_parent").asDouble();
    }

    double stock(String item) throws Exception {
        String v = query("select coalesce(sum(actual_qty), 0) from bin where item_code = '" + item + "'");
        return v == null ? 0 : Double.parseDouble(v);
    }

    double stockValue(String item) throws Exception {
        String v = query("select coalesce(sum(stock_value), 0) from bin where item_code = '" + item + "'");
        return v == null ? 0 : Double.parseDouble(v);
    }

    double binColumn(String item, String column) throws Exception {
        String v = query("select " + column + " from bin where item_code = '" + item + "' and warehouse = 'Negozio'");
        return v == null ? 0 : Double.parseDouble(v);
    }

    static String query(String sql) throws Exception {
        String url = POSTGRES.getJdbcUrl().replaceAll("/[^/?]+(\\?|$)", "/tenant_produzione$1");
        try (var c = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    static String enc(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }

    void assertError(ResultActions result, String text) throws Exception {
        JsonNode body = read(result.andExpect(status().is4xxClientError()));
        assertThat(body.at("/message").asText()).contains(text);
    }

    JsonNode getJson(String path) throws Exception {
        return read(as(STAFF, get(path)).andExpect(status().isOk()));
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
