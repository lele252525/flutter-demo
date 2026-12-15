/*
 * Prove del magazzino del gestionale. Molti casi sono tradotti dai test di ERPNext
 * (erpnext/stock/doctype/stock_entry/test_stock_entry.py, stock_reconciliation/
 * test_stock_reconciliation.py, erpnext/stock/tests/test_valuation.py: TestLIFOValuationSLE).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in JUnit 5 + MockMvc.
 */
package it.appnegozi.shop.erp.stock;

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
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gestionale di magazzino con un PostgreSQL vero in Docker. */
@SpringBootTest(properties = {"AUTH_SERVICE_URL=http://localhost:1", "INTERNAL_API_KEY=test"})
@AutoConfigureMockMvc
class ErpStockTest {

    static final UUID SHOP = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000001");
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
    static final String RECEIPT = "Material Receipt";
    static final String ISSUE = "Material Issue";
    static final String TRANSFER = "Material Transfer";

    static {
        POSTGRES.start();
        try (var c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var s = c.createStatement()) {
            s.execute("create database tenant_gestionale");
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

    @BeforeEach
    void shop() {
        when(directory.datasourceOf(any())).thenReturn(new TenantDatasource(SHOP, "gestionale",
                "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/tenant_gestionale",
                POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    static final String OWNER = TestTokens.token(SHOP, "gestionale", "OWNER");
    static final String STAFF = TestTokens.token(SHOP, "gestionale", "STAFF");
    static final String CUSTOMER = TestTokens.token(SHOP, "gestionale", "CUSTOMER");

    // =====================================================================
    // Valorizzazione
    // =====================================================================

    @Test
    void fifoEsceLaMerceEntrataPerPrima() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 10, 10);
        receipt(item, "Negozio", 10, 20);
        JsonNode out = issue(item, "Negozio", 15);

        // (10 x 10 + 5 x 20) / 15
        assertThat(out.at("/items/0/basic_rate").asDouble()).isCloseTo(13.333333333, within(1e-6));
        assertThat(out.at("/total_outgoing_value").asDouble()).isEqualTo(200.0);
        JsonNode bin = balance(item, "Negozio");
        assertThat(bin.at("/bal_qty").asDouble()).isEqualTo(5.0);
        assertThat(bin.at("/bal_val").asDouble()).isEqualTo(100.0);
        assertThat(bin.at("/val_rate").asDouble()).isEqualTo(20.0);
    }

    @Test
    void mediaMobile() throws Exception {
        String item = newItem("Moving Average");
        receipt(item, "Negozio", 10, 10);
        receipt(item, "Negozio", 10, 20);
        issue(item, "Negozio", 5);

        JsonNode bin = balance(item, "Negozio");
        assertThat(bin.at("/val_rate").asDouble()).isEqualTo(15.0);
        assertThat(bin.at("/bal_qty").asDouble()).isEqualTo(15.0);
        assertThat(bin.at("/bal_val").asDouble()).isEqualTo(225.0);
    }

    /** Tradotto da TestLIFOValuationSLE.test_lifo_values. */
    @Test
    void lifoCodaDopoOgniMovimento() throws Exception {
        String item = newItem("LIFO");
        receipt(item, "Negozio", 1, 1);
        receipt(item, "Negozio", 2, 2);
        issue(item, "Negozio", 1);
        assertQueue(item, "[[1.0,1.0],[1.0,2.0]]");
        receipt(item, "Negozio", 3, 3);
        assertQueue(item, "[[1.0,1.0],[1.0,2.0],[3.0,3.0]]");
        issue(item, "Negozio", 4);
        assertQueue(item, "[[1.0,1.0]]");
        receipt(item, "Negozio", 4, 4);
        assertQueue(item, "[[1.0,1.0],[4.0,4.0]]");
        issue(item, "Negozio", 5);
        assertThat(balance(item, "Negozio")).isNull(); // tutto esaurito
        receipt(item, "Negozio", 5, 5);
        assertQueue(item, "[[5.0,5.0]]");
    }

    // =====================================================================
    // Giacenza negativa
    // =====================================================================

    @Test
    void nonSiScaricaMerceCheNonCe() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 2, 10);
        entry(ISSUE, null, item, "Negozio", null, 5, null, true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Servono altre 3 unità")));
        // niente è cambiato
        assertThat(balance(item, "Negozio").at("/bal_qty").asDouble()).isEqualTo(2.0);
    }

    @Test
    void conGiacenzaNegativaConsentitaSullArticoloSiScarica() throws Exception {
        String item = newItem(null, Map.of("allow_negative_stock", true, "valuation_rate", 7));
        JsonNode out = issue(item, "Negozio", 3);
        assertThat(out.at("/items/0/basic_rate").asDouble()).isEqualTo(7.0); // costo di riserva dall'articolo
        assertThat(balance(item, "Negozio").at("/bal_qty").asDouble()).isEqualTo(-3.0);
    }

    // =====================================================================
    // Trasferimenti, annullamenti, retrodatazioni
    // =====================================================================

    @Test
    void trasferimentoPortaIlValoreNellAltroMagazzino() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 10, 10);
        receipt(item, "Negozio", 10, 20);
        JsonNode t = read(entry(TRANSFER, null, item, "Negozio", "Magazzino", 12, null, true)
                .andExpect(status().isCreated()));

        assertThat(t.at("/total_outgoing_value").asDouble()).isEqualTo(140.0); // 10x10 + 2x20
        assertThat(t.at("/value_difference").asDouble()).isEqualTo(0.0);
        assertThat(balance(item, "Negozio").at("/bal_val").asDouble()).isEqualTo(160.0);
        assertThat(balance(item, "Magazzino").at("/bal_qty").asDouble()).isEqualTo(12.0);
        assertThat(balance(item, "Magazzino").at("/bal_val").asDouble()).isEqualTo(140.0);
    }

    @Test
    void trasferimentoNelloStessoMagazzinoNonSiFa() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 1, 1);
        entry(TRANSFER, null, item, "Negozio", "Negozio", 1, null, true)
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void annullareUnCaricoTogliLaMerce() throws Exception {
        String item = newItem(null);
        JsonNode in = receipt(item, "Negozio", 10, 10);
        receipt(item, "Negozio", 5, 12);
        as(OWNER, post("/api/manage/erp/stock-entries/" + in.at("/name").asString() + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docstatus").value(2));
        JsonNode bin = balance(item, "Negozio");
        assertThat(bin.at("/bal_qty").asDouble()).isEqualTo(5.0);
        assertThat(bin.at("/bal_val").asDouble()).isEqualTo(60.0);
    }

    @Test
    void nonSiAnnullaUnCaricoGiaVenduto() throws Exception {
        String item = newItem(null);
        JsonNode in = receipt(item, "Negozio", 10, 10);
        issue(item, "Negozio", 8);
        as(OWNER, post("/api/manage/erp/stock-entries/" + in.at("/name").asString() + "/cancel"))
                .andExpect(status().isUnprocessableContent());
        assertThat(balance(item, "Negozio").at("/bal_qty").asDouble()).isEqualTo(2.0);
    }

    @Test
    void ilCommessoNonAnnulla() throws Exception {
        String item = newItem(null);
        JsonNode in = receipt(item, "Negozio", 1, 1);
        as(STAFF, post("/api/manage/erp/stock-entries/" + in.at("/name").asString() + "/cancel"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unCaricoRetrodatatoRicalcolaICostiSuccessivi() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 10, 10);
        JsonNode out = issue(item, "Negozio", 5);
        assertThat(out.at("/total_outgoing_value").asDouble()).isEqualTo(50.0);

        // carico di ieri a 30: in FIFO lo scarico di oggi esce da lì
        LocalDate yesterday = LocalDate.now(ZoneId.of("Europe/Rome")).minusDays(1);
        entry(RECEIPT, yesterday, item, null, "Negozio", 10, 30.0, true).andExpect(status().isCreated());

        JsonNode recalculated = getJson("/api/manage/erp/stock-entries/" + out.at("/name").asString());
        assertThat(recalculated.at("/items/0/basic_rate").asDouble()).isEqualTo(30.0);
        assertThat(recalculated.at("/total_outgoing_value").asDouble()).isEqualTo(150.0);
        JsonNode bin = balance(item, "Negozio");
        assertThat(bin.at("/bal_qty").asDouble()).isEqualTo(15.0);
        assertThat(bin.at("/bal_val").asDouble()).isEqualTo(250.0); // 5 x 30 + 10 x 10
    }

    @Test
    void bozzaModificabilePoiConfermata() throws Exception {
        String item = newItem(null);
        JsonNode draft = read(entry(RECEIPT, null, item, null, "Negozio", 3, 5.0, false).andExpect(status().isCreated()));
        String name = draft.at("/name").asString();
        assertThat(name).startsWith("MAT-STE-" + LocalDate.now().getYear() + "-");
        assertThat(draft.at("/docstatus").asInt()).isZero();
        assertThat(balance(item, "Negozio")).isNull(); // la bozza non muove nulla

        as(STAFF, put("/api/manage/erp/stock-entries/" + name).contentType(MediaType.APPLICATION_JSON)
                .content(entryJson(RECEIPT, null, item, null, "Negozio", 4, 5.0))).andExpect(status().isOk());
        as(STAFF, post("/api/manage/erp/stock-entries/" + name + "/submit"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.docstatus").value(1));
        assertThat(balance(item, "Negozio").at("/bal_qty").asDouble()).isEqualTo(4.0);

        // confermato: non si modifica più
        as(STAFF, put("/api/manage/erp/stock-entries/" + name).contentType(MediaType.APPLICATION_JSON)
                .content(entryJson(RECEIPT, null, item, null, "Negozio", 9, 5.0))).andExpect(status().isUnprocessableContent());
    }

    // =====================================================================
    // Inventario e giacenza iniziale
    // =====================================================================

    @Test
    void inventarioImponeLaMerceContata() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 10, 10);
        JsonNode reco = read(as(STAFF, post("/api/manage/erp/stock-reconciliations?submit=true")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("set_warehouse", "Negozio",
                        "items", List.of(Map.of("item_code", item, "qty", 7, "valuation_rate", 12))))))
                .andExpect(status().isCreated()));

        assertThat(reco.at("/name").asString()).startsWith("MAT-RECO-");
        assertThat(reco.at("/items/0/current_qty").asDouble()).isEqualTo(10.0);
        assertThat(reco.at("/items/0/quantity_difference").asDouble()).isEqualTo(-3.0);
        assertThat(reco.at("/difference_amount").asDouble()).isEqualTo(-16.0); // 84 - 100
        JsonNode bin = balance(item, "Negozio");
        assertThat(bin.at("/bal_qty").asDouble()).isEqualTo(7.0);
        assertThat(bin.at("/bal_val").asDouble()).isEqualTo(84.0);

        // dopo l'inventario FIFO riparte da un solo mucchio [7, 12]
        assertQueue(item, "[[7.0,12.0]]");
    }

    @Test
    void inventarioSenzaCambiamentiNonSiRegistra() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 4, 10);
        as(STAFF, post("/api/manage/erp/stock-reconciliations?submit=true").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("items",
                        List.of(Map.of("item_code", item, "warehouse", "Negozio", "qty", 4))))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Nessun articolo cambia di quantità o di valore"));
    }

    @Test
    void articoloConGiacenzaInizialeEPrezzo() throws Exception {
        String code = "INI-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item_code", code);
        body.put("item_name", "Occhiale prova");
        body.put("valuation_rate", 40);
        body.put("standard_rate", 99);
        body.put("opening_stock", 6);
        JsonNode created = read(as(OWNER, post("/api/manage/erp/items").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated()));

        assertThat(created.at("/stock/0/warehouse").asString()).isEqualTo("Negozio");
        assertThat(created.at("/stock/0/actual_qty").asDouble()).isEqualTo(6.0);
        assertThat(created.at("/stock/0/stock_value").asDouble()).isEqualTo(240.0);
        assertThat(created.at("/prices/0/price_list").asString()).isEqualTo("Listino vendita");
        assertThat(created.at("/prices/0/price_list_rate").asDouble()).isEqualTo(99.0);
    }

    // =====================================================================
    // Articoli: codici a barre, unità, campi bloccati
    // =====================================================================

    @Test
    void codiceABarreUnicoEValido() throws Exception {
        String ean = "8001234567897"; // cifra di controllo giusta
        String first = newItem(null, Map.of("barcodes", List.of(Map.of("barcode", ean, "barcode_type", "EAN"))));
        assertThat(first).isNotNull();

        Map<String, Object> dup = itemBody("DUP-" + UUID.randomUUID().toString().substring(0, 6));
        dup.put("barcodes", List.of(Map.of("barcode", ean)));
        as(OWNER, post("/api/manage/erp/items").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(dup)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("già usato")));

        Map<String, Object> bad = itemBody("BAD-" + UUID.randomUUID().toString().substring(0, 6));
        bad.put("barcodes", List.of(Map.of("barcode", "8001234567890", "barcode_type", "EAN")));
        as(OWNER, post("/api/manage/erp/items").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(bad)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("non è un codice EAN valido")));
    }

    @Test
    void caricoConLoScannerInConfezioni() throws Exception {
        String barcode = "2" + String.valueOf(System.nanoTime()).substring(0, 11);
        String item = newItem(null, Map.of(
                "uoms", List.of(Map.of("uom", "Conf", "conversion_factor", 6)),
                "barcodes", List.of(Map.of("barcode", barcode, "uom", "Conf"))));

        // riga con solo il codice a barre: l'articolo e l'unità (Conf da 6) arrivano da lì
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("barcode", barcode);
        row.put("qty", 2);
        row.put("basic_rate", 3);
        JsonNode in = read(as(STAFF, post("/api/manage/erp/stock-entries?submit=true").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("purpose", RECEIPT, "to_warehouse", "Negozio", "items", List.of(row)))))
                .andExpect(status().isCreated()));
        assertThat(in.at("/items/0/item_code").asString()).isEqualTo(item);
        assertThat(in.at("/items/0/uom").asString()).isEqualTo("Conf");
        assertThat(in.at("/items/0/transfer_qty").asDouble()).isEqualTo(12.0);
        assertThat(in.at("/total_amount").asDouble()).isEqualTo(36.0); // 12 pezzi a 3
        assertThat(balance(item, "Negozio").at("/bal_qty").asDouble()).isEqualTo(12.0);

        as(STAFF, get("/api/manage/erp/items/barcode/" + barcode)).andExpect(status().isOk())
                .andExpect(jsonPath("$.item.item_code").value(item));
    }

    @Test
    void pezziSoloInteri() throws Exception {
        String item = newItem(null);
        entry(RECEIPT, null, item, null, "Negozio", 1.5, 1.0, true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("numero intero")));
    }

    @Test
    void conMovimentiNonSiCambiaLUnitaDiMagazzino() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 1, 1);
        Map<String, Object> body = itemBody(item);
        body.put("stock_uom", "Kg");
        as(OWNER, put("/api/manage/erp/items/" + item).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("unità di magazzino")));
    }

    @Test
    void ilClienteNonVedeIlGestionale() throws Exception {
        as(CUSTOMER, get("/api/manage/erp/items")).andExpect(status().isForbidden());
    }

    @Test
    void registroDiMagazzino() throws Exception {
        String item = newItem(null);
        receipt(item, "Negozio", 3, 2);
        issue(item, "Negozio", 1);
        JsonNode ledger = getJson("/api/manage/erp/reports/stock-ledger?item=" + item);
        assertThat(ledger.size()).isEqualTo(2);
        assertThat(ledger.at("/0/actual_qty").asDouble()).isEqualTo(-1.0); // il più recente per primo
        assertThat(ledger.at("/0/qty_after_transaction").asDouble()).isEqualTo(2.0);
        assertThat(ledger.at("/1/voucher_type").asString()).isEqualTo("Stock Entry");
    }

    // =====================================================================
    // Aiuti
    // =====================================================================

    static org.assertj.core.data.Offset<Double> within(double v) {
        return org.assertj.core.data.Offset.offset(v);
    }

    Map<String, Object> itemBody(String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item_code", code);
        body.put("item_name", "Articolo " + code);
        return body;
    }

    String newItem(String valuationMethod) throws Exception {
        return newItem(valuationMethod, Map.of());
    }

    String newItem(String valuationMethod, Map<String, Object> extra) throws Exception {
        String code = "ART-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> body = itemBody(code);
        if (valuationMethod != null) body.put("valuation_method", valuationMethod);
        body.putAll(extra);
        as(OWNER, post("/api/manage/erp/items").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated());
        return code;
    }

    JsonNode receipt(String item, String warehouse, double qty, double rate) throws Exception {
        return read(entry(RECEIPT, null, item, null, warehouse, qty, rate, true).andExpect(status().isCreated()));
    }

    JsonNode issue(String item, String warehouse, double qty) throws Exception {
        return read(entry(ISSUE, null, item, warehouse, null, qty, null, true).andExpect(status().isCreated()));
    }

    ResultActions entry(String purpose, LocalDate date, String item, String from, String to, double qty, Double rate,
                        boolean submit) throws Exception {
        return as(STAFF, post("/api/manage/erp/stock-entries?submit=" + submit).contentType(MediaType.APPLICATION_JSON)
                .content(entryJson(purpose, date, item, from, to, qty, rate)));
    }

    String entryJson(String purpose, LocalDate date, String item, String from, String to, double qty, Double rate) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("item_code", item);
        row.put("qty", qty);
        if (rate != null) row.put("basic_rate", rate);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("purpose", purpose);
        if (date != null) {
            body.put("set_posting_time", true);
            body.put("posting_date", date.toString());
            body.put("posting_time", "12:00:00");
        }
        if (from != null) body.put("from_warehouse", from);
        if (to != null) body.put("to_warehouse", to);
        body.put("items", new ArrayList<>(List.of(row)));
        return json.writeValueAsString(body);
    }

    /** La riga del report giacenze per articolo e magazzino, o null se non ce n'è. */
    JsonNode balance(String item, String warehouse) throws Exception {
        JsonNode rows = getJson("/api/manage/erp/reports/stock-balance?item=" + item + "&warehouse=" + warehouse);
        return rows.isEmpty() ? null : rows.get(0);
    }

    void assertQueue(String item, String expected) throws Exception {
        String queue = POSTGRES_QUERY("select stock_queue::text from stock_ledger_entry where item_code = '" + item
                + "' and not is_cancelled order by posting_datetime desc, creation desc limit 1");
        assertThat(json.readTree(queue)).isEqualTo(json.readTree(expected));
    }

    static String POSTGRES_QUERY(String sql) throws Exception {
        String url = POSTGRES.getJdbcUrl().replaceAll("/[^/?]+(\\?|$)", "/tenant_gestionale$1");
        try (var c = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             var s = c.createStatement(); var rs = s.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    JsonNode getJson(String path) throws Exception {
        return read(as(STAFF, get(path)).andExpect(status().isOk()));
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    ResultActions as(String token, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
