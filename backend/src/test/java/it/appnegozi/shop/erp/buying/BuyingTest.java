/*
 * Prove degli acquisti: fornitori, ordini, ricevimenti con resi, fatture con pagamenti,
 * scadenzario e proposte d'ordine. Le regole vengono da ERPNext e dall'MVP "SGA".
 */
package it.appnegozi.shop.erp.buying;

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
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Acquisti e fornitori con un PostgreSQL vero in Docker. */
@SpringBootTest(properties = {"AUTH_SERVICE_URL=http://localhost:1", "INTERNAL_API_KEY=test"})
@AutoConfigureMockMvc
class BuyingTest {

    static final UUID SHOP = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000003");
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
    static final String API = "/api/manage/erp";

    static {
        POSTGRES.start();
        try (var c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var st = c.createStatement()) {
            st.execute("create database tenant_acquisti");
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

    static final String OWNER = TestTokens.token(SHOP, "acquisti", "OWNER");
    static final String STAFF = TestTokens.token(SHOP, "acquisti", "STAFF");

    /** Suffisso dei codici: le prove condividono il database. */
    String s;

    @BeforeEach
    void shop() {
        when(directory.datasourceOf(any())).thenReturn(new TenantDatasource(SHOP, "acquisti",
                "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/tenant_acquisti",
                POSTGRES.getUsername(), POSTGRES.getPassword()));
        s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    // =====================================================================
    // fornitori
    // =====================================================================

    @Test
    void fornitoreConPartitaIvaControllata() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("supplier_name", "Lenti Srl " + s);
        body.put("tax_id", "12345678901");
        assertError(as(STAFF, post(API + "/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))), "Partita IVA 12345678901 non valida");

        body.put("tax_id", null);
        assertError(as(STAFF, post(API + "/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))), "almeno partita IVA o codice fiscale");

        body.put("tax_id", "IT 0123456789" + "7");
        body.put("province", "mi");
        body.put("iban", "IT60 X054 2811 1010 0000 0123 456");
        body.put("payment_days", 30);
        body.put("payment_end_of_month", true);
        JsonNode created = read(as(STAFF, post(API + "/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated()));
        assertThat(created.at("/tax_id").asText()).isEqualTo("01234567897");
        assertThat(created.at("/province").asText()).isEqualTo("MI");
        assertThat(created.at("/iban").asText()).isEqualTo("IT60X0542811101000000123456");
        assertThat(created.at("/name").asText()).startsWith("FOR-");
        assertThat(created.at("/payment_terms").asText()).isEqualTo("30 gg data fattura fine mese");

        // stessa partita IVA: è già di un altro fornitore
        body.put("supplier_name", "Doppione " + s);
        assertError(as(STAFF, post(API + "/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))), "è già del fornitore");

        // IBAN sbagliato
        body.put("tax_id", null);
        body.put("fiscal_code", "RSSMRA80A01F205X");
        body.put("iban", "IT61X0542811101000000123456");
        assertError(as(STAFF, post(API + "/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))), "IBAN non valido");

        // mai usato: si elimina (solo il titolare)
        String code = created.at("/name").asText();
        as(STAFF, delete(API + "/suppliers/" + code)).andExpect(status().isForbidden());
        as(OWNER, delete(API + "/suppliers/" + code)).andExpect(status().isNoContent());
    }

    @Test
    void fornitoreUsatoNonSiElimina() throws Exception {
        String sup = supplier("Usato", 0, false);
        String item = item("USA", 2, null);
        order(sup, List.of(line(item, 1, null)), false);
        assertError(as(OWNER, delete(API + "/suppliers/" + sup)), "Se non serve più, disattivalo");
    }

    // =====================================================================
    // ordine, ricevimento, evasione
    // =====================================================================

    @Test
    void ordineInConfezioniRicevutoInDueVolte() throws Exception {
        String sup = supplier("Confezioni", 0, false);
        String item = item("CONF", 0, Map.of("uoms", List.of(Map.of("uom", "Conf", "conversion_factor", 6))));
        // prezzo concordato: 30 € la confezione
        itemSupplier(item, sup, "Conf", 30.0, "CODFOR-" + s);

        Map<String, Object> l = line(item, 2, null);
        l.put("discount_pct", 10);
        JsonNode po = order(sup, List.of(l), true);
        String name = po.at("/name").asText();
        assertThat(po.at("/status").asText()).isEqualTo("To Receive");
        assertThat(po.at("/items/0/uom").asText()).isEqualTo("Conf");
        assertThat(po.at("/items/0/rate").asDouble()).isEqualTo(30.0);
        assertThat(po.at("/items/0/supplier_part_no").asText()).isEqualTo("CODFOR-" + s);
        assertThat(po.at("/items/0/stock_qty").asDouble()).isEqualTo(12.0);
        assertThat(po.at("/net_total").asDouble()).isEqualTo(54.0);
        assertThat(po.at("/total_taxes").asDouble()).isEqualTo(11.88);
        assertThat(po.at("/grand_total").asDouble()).isEqualTo(65.88);
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(12.0);
        assertThat(binColumn(item, "projected_qty")).isEqualTo(12.0);

        // arriva una confezione: al prezzo netto dell'ordine, 27 € = 4,5 € al pezzo
        JsonNode form = getJson(API + "/purchase-orders/" + name + "/receipt-form");
        assertThat(form.at("/items/0/qty").asDouble()).isEqualTo(2.0);
        assertThat(form.at("/items/0/rate").asDouble()).isEqualTo(27.0);
        JsonNode r1 = receive(form, 1.0, "DDT-1");
        assertThat(r1.at("/status").asText()).isEqualTo("Completed");
        assertThat(r1.at("/stock_entry").asText()).startsWith("MAT-STE-");
        assertThat(stock(item)).isEqualTo(6.0);
        assertThat(stockValue(item)).isEqualTo(27.0);
        JsonNode after = getJson(API + "/purchase-orders/" + name);
        assertThat(after.at("/per_received").asDouble()).isEqualTo(50.0);
        assertThat(after.at("/status").asText()).isEqualTo("To Receive");
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(6.0);

        // in ritardo? la consegna prevista è oggi: non ancora
        assertThat(getJson(API + "/reports/to-receive?late=true&item=" + item).size()).isZero();
        assertThat(getJson(API + "/reports/to-receive?item=" + item).at("/0/pending_stock_qty").asDouble()).isEqualTo(6.0);

        // ne restano 6 Pz: 2 confezioni sono troppe
        JsonNode again = getJson(API + "/purchase-orders/" + name + "/receipt-form");
        assertThat(again.at("/items/0/qty").asDouble()).isEqualTo(1.0);
        Map<String, Object> tooMuch = formToMap(again, 2.0, null);
        assertError(as(STAFF, post(API + "/purchase-receipts?submit=true").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(tooMuch))), "restano da ricevere 6 Pz");

        receive(again, 1.0, "DDT-2");
        JsonNode done = getJson(API + "/purchase-orders/" + name);
        assertThat(done.at("/status").asText()).isEqualTo("Completed");
        assertThat(done.at("/per_received").asDouble()).isEqualTo(100.0);
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(0.0);
        assertThat(stock(item)).isEqualTo(12.0);

        // ultimo prezzo pagato e fornitore abituale
        JsonNode sups = getJson(API + "/items/" + item + "/suppliers");
        assertThat(sups.at("/0/is_default").asBoolean()).isTrue();
        assertThat(sups.at("/0/last_purchase_rate").asDouble()).isEqualTo(4.5);
        assertThat(getJson(API + "/items/" + item + "/purchase-prices").at("/0/rate").asDouble()).isEqualTo(4.5);
    }

    @Test
    void tolleranzaSulRicevuto() throws Exception {
        String sup = supplier("Tolleranza", 0, false);
        String item = item("TOL", 1, null);
        JsonNode po = order(sup, List.of(line(item, 10, 1.0)), true);
        putJson(API + "/buying-settings", Map.of("over_receipt_allowance", 10, "default_vat_rate", 22));
        try {
            JsonNode form = getJson(API + "/purchase-orders/" + po.at("/name").asText() + "/receipt-form");
            assertError(as(STAFF, post(API + "/purchase-receipts?submit=true").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(formToMap(form, 12.0, null)))), "al massimo 11");
            receive(form, 11.0, null);
            assertThat(getJson(API + "/purchase-orders/" + po.at("/name").asText()).at("/status").asText())
                    .isEqualTo("Completed");
        } finally {
            putJson(API + "/buying-settings", Map.of("over_receipt_allowance", 0, "default_vat_rate", 22));
        }
    }

    @Test
    void chiusuraRiaperturaEAnnullamento() throws Exception {
        String sup = supplier("Chiusura", 0, false);
        String item = item("CHI", 1, null);
        String name = order(sup, List.of(line(item, 5, 1.0)), true).at("/name").asText();
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(5.0);

        as(STAFF, post(API + "/purchase-orders/" + name + "/close")).andExpect(status().isOk());
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(0.0);
        as(STAFF, post(API + "/purchase-orders/" + name + "/reopen")).andExpect(status().isOk());
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(5.0);

        // annullare è del titolare, e solo se non è arrivato niente
        as(STAFF, post(API + "/purchase-orders/" + name + "/cancel")).andExpect(status().isForbidden());
        receive(getJson(API + "/purchase-orders/" + name + "/receipt-form"), 2.0, null);
        assertError(as(OWNER, post(API + "/purchase-orders/" + name + "/cancel")), "annulla prima i ricevimenti");

        String other = order(sup, List.of(line(item, 3, 1.0)), true).at("/name").asText();
        JsonNode cancelled = read(as(OWNER, post(API + "/purchase-orders/" + other + "/cancel")).andExpect(status().isOk()));
        assertThat(cancelled.at("/status").asText()).isEqualTo("Cancelled");
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(3.0);   // restano i 3 del primo ordine
    }

    @Test
    void ilCaricoDelRicevimentoSiAnnullaSoloDalRicevimento() throws Exception {
        String sup = supplier("Carico", 0, false);
        String item = item("CAR", 1, null);
        String name = order(sup, List.of(line(item, 4, 2.0)), true).at("/name").asText();
        JsonNode r = receive(getJson(API + "/purchase-orders/" + name + "/receipt-form"), 4.0, null);
        String entry = r.at("/stock_entry").asText();
        assertError(as(OWNER, post(API + "/stock-entries/" + entry + "/cancel")), "si annulla dal ricevimento");

        // annullato il ricevimento: merce fuori, ordine di nuovo da ricevere
        JsonNode c = read(as(OWNER, post(API + "/purchase-receipts/" + r.at("/name").asText() + "/cancel"))
                .andExpect(status().isOk()));
        assertThat(c.at("/status").asText()).isEqualTo("Cancelled");
        assertThat(stock(item)).isEqualTo(0.0);
        assertThat(getJson(API + "/purchase-orders/" + name).at("/status").asText()).isEqualTo("To Receive");
        assertThat(binColumn(item, "ordered_qty")).isEqualTo(4.0);
    }

    @Test
    void resoAlFornitore() throws Exception {
        String sup = supplier("Reso", 0, false);
        String item = item("RES", 1, null);
        String name = order(sup, List.of(line(item, 10, 2.0)), true).at("/name").asText();
        JsonNode r = receive(getJson(API + "/purchase-orders/" + name + "/receipt-form"), 10.0, null);
        String receipt = r.at("/name").asText();

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("receipt_item", r.at("/items/0/name").asText());
        row.put("qty", 11);
        assertError(as(STAFF, post(API + "/purchase-receipts/" + receipt + "/return").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("items", List.of(row))))), "al massimo 10");
        row.put("qty", 3);
        JsonNode ret = read(as(STAFF, post(API + "/purchase-receipts/" + receipt + "/return")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("items", List.of(row)))))
                .andExpect(status().isCreated()));
        assertThat(ret.at("/is_return").asBoolean()).isTrue();
        assertThat(ret.at("/name").asText()).startsWith("MAT-PRE-RET-");
        assertThat(stock(item)).isEqualTo(7.0);
        JsonNode po = getJson(API + "/purchase-orders/" + name);
        assertThat(po.at("/status").asText()).isEqualTo("To Receive");
        assertThat(po.at("/items/0/received_qty").asDouble()).isEqualTo(7.0);
        assertThat(getJson(API + "/purchase-receipts/" + receipt).at("/items/0/returned_qty").asDouble()).isEqualTo(3.0);

        // il ricevimento con un reso non si annulla prima del reso
        assertError(as(OWNER, post(API + "/purchase-receipts/" + receipt + "/cancel")), "annulla prima il reso");
        as(OWNER, post(API + "/purchase-receipts/" + ret.at("/name").asText() + "/cancel")).andExpect(status().isOk());
        assertThat(stock(item)).isEqualTo(10.0);
        assertThat(getJson(API + "/purchase-orders/" + name).at("/status").asText()).isEqualTo("Completed");
    }

    @Test
    void ilRicevimentoCreaIlLottoDaSolo() throws Exception {
        String sup = supplier("Lotti", 0, false);
        String item = item("LOT", 1, Map.of("has_batch_no", true, "create_new_batch", true));
        String name = order(sup, List.of(line(item, 5, 3.0)), true).at("/name").asText();
        JsonNode r = receive(getJson(API + "/purchase-orders/" + name + "/receipt-form"), 5.0, null);
        assertThat(r.at("/items/0/batch_no").asText()).isNotBlank();
        assertThat(getJson(API + "/batches/" + r.at("/items/0/batch_no").asText()).at("/item").asText()).isEqualTo(item);
    }

    // =====================================================================
    // fatture e pagamenti
    // =====================================================================

    @Test
    void fatturaConCastellettoDuplicatiEPagamenti() throws Exception {
        String sup = supplier("Fattura", 30, true);
        String item = item("FAT", 1, null);
        String order = order(sup, List.of(line(item, 10, 10.0)), true).at("/name").asText();
        JsonNode r = receive(getJson(API + "/purchase-orders/" + order + "/receipt-form"), 10.0, "DDT-F");
        String receipt = r.at("/name").asText();

        // la fattura è del titolare
        as(STAFF, get(API + "/purchase-receipts/" + receipt + "/invoice-form")).andExpect(status().isForbidden());
        JsonNode form = read(as(OWNER, get(API + "/purchase-receipts/" + receipt + "/invoice-form"))
                .andExpect(status().isOk()));
        Map<String, Object> invoice = json.convertValue(form, Map.class);
        invoice.put("bill_no", "FT-" + s);
        invoice.put("bill_date", "2026-01-15");
        invoice.put("posting_date", "2026-01-20");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = new java.util.ArrayList<>((List<Map<String, Object>>) invoice.get("items"));
        Map<String, Object> transport = new LinkedHashMap<>();
        transport.put("description", "Spese di trasporto");
        transport.put("rate", 10);
        transport.put("vat_rate", 22);
        rows.add(transport);
        Map<String, Object> stamp = new LinkedHashMap<>();
        stamp.put("description", "Bollo");
        stamp.put("rate", 2);
        stamp.put("vat_rate", 0);
        rows.add(stamp);
        invoice.put("items", rows);
        assertError(as(OWNER, post(API + "/purchase-invoices").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(invoice))), "indica la natura IVA");
        stamp.put("vat_nature", "N1");

        JsonNode pi = read(as(OWNER, post(API + "/purchase-invoices?submit=true").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(invoice))).andExpect(status().isCreated()));
        String name = pi.at("/name").asText();
        // 100 + 10 al 22 % e 2 senza IVA (N1)
        assertThat(pi.at("/net_total").asDouble()).isEqualTo(112.0);
        assertThat(pi.at("/total_taxes").asDouble()).isEqualTo(24.2);
        assertThat(pi.at("/grand_total").asDouble()).isEqualTo(136.2);
        assertThat(pi.at("/vat/0/vat_rate").asDouble()).isEqualTo(22.0);
        assertThat(pi.at("/vat/0/taxable").asDouble()).isEqualTo(110.0);
        assertThat(pi.at("/vat/1/vat_nature").asText()).isEqualTo("N1");
        // 30 gg data fattura fine mese: 15/1 + 30 = 14/2 → 28/2
        assertThat(pi.at("/due_date").asText()).isEqualTo("2026-02-28");
        assertThat(pi.at("/payment_status").asText()).isEqualTo("Overdue");
        assertThat(getJson(API + "/purchase-receipts/" + receipt).at("/per_billed").asDouble()).isEqualTo(100.0);
        assertThat(getJson(API + "/purchase-orders/" + order).at("/per_billed").asDouble()).isEqualTo(100.0);

        // la stessa fattura due volte no
        assertError(as(OWNER, post(API + "/purchase-invoices").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(invoice))), "è già registrata");

        // pagamenti: acconto, troppo, saldo
        JsonNode p1 = read(as(OWNER, post(API + "/purchase-invoices/" + name + "/payments")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("amount", 36.2))))
                .andExpect(status().isCreated()));
        assertThat(p1.at("/outstanding_amount").asDouble()).isEqualTo(100.0);
        assertError(as(OWNER, post(API + "/purchase-invoices/" + name + "/payments").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("amount", 150)))), "Importo superiore al residuo");
        assertError(as(OWNER, post(API + "/purchase-invoices/" + name + "/cancel")), "eliminali prima");

        // il debito lo vede il titolare, non il commesso
        assertThat(read(as(OWNER, get(API + "/suppliers?q=" + sup))).at("/0/outstanding").asDouble()).isEqualTo(100.0);
        assertThat(getJson(API + "/suppliers?q=" + sup).at("/0/outstanding").asDouble()).isZero();
        assertThat(getJson(API + "/suppliers?q=" + sup).at("/0/open_orders").asInt()).isZero();

        JsonNode payables = read(as(OWNER, get(API + "/reports/payables?supplier=" + sup)).andExpect(status().isOk()));
        assertThat(payables.at("/overdue").asDouble()).isEqualTo(100.0);
        assertThat(payables.at("/by_supplier/0/outstanding").asDouble()).isEqualTo(100.0);

        JsonNode paid = read(as(OWNER, post(API + "/purchase-invoices/" + name + "/payments")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("mode_of_payment", "Contanti"))))
                .andExpect(status().isCreated()));
        assertThat(paid.at("/outstanding_amount").asDouble()).isEqualTo(0.0);
        assertThat(paid.at("/payment_status").asText()).isEqualTo("Paid");
        assertThat(paid.at("/payments").size()).isEqualTo(2);

        // un pagamento sbagliato si toglie e il residuo torna
        JsonNode back = read(as(OWNER, delete(API + "/supplier-payments/" + paid.at("/payments/1/name").asText()))
                .andExpect(status().isOk()));
        assertThat(back.at("/outstanding_amount").asDouble()).isEqualTo(100.0);
        assertThat(back.at("/payment_status").asText()).isEqualTo("Overdue");
    }

    @Test
    void laDataDiRegistrazioneNonPrecedeLaFattura() throws Exception {
        String sup = supplier("Date", 0, false);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("description", "Consulenza");
        row.put("rate", 50);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("supplier", sup);
        body.put("bill_no", "1");
        body.put("bill_date", "2026-03-10");
        body.put("posting_date", "2026-03-01");
        body.put("items", List.of(row));
        assertError(as(OWNER, post(API + "/purchase-invoices").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))), "non può precedere la data del documento");
    }

    // =====================================================================
    // proposte d'ordine
    // =====================================================================

    @Test
    void proposteDalRiordinoInConfezioni() throws Exception {
        String sup = supplier("Proposte", 0, false);
        String item = item("PRO", 1, Map.of("safety_stock", 10,
                "uoms", List.of(Map.of("uom", "Conf", "conversion_factor", 6))));
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("item_code", item);
        f.put("supplier", sup);
        f.put("uom", "Conf");
        f.put("price", 12);
        f.put("lead_time_days", 5);
        as(STAFF, put(API + "/item-suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(f))).andExpect(status().isOk());

        JsonNode proposal = null;
        for (JsonNode p : getJson(API + "/purchase-proposals")) {
            if (p.at("/item_code").asText().equals(item)) proposal = p;
        }
        assertThat(proposal).isNotNull();
        assertThat(proposal.at("/supplier").asText()).isEqualTo(sup);
        assertThat(proposal.at("/needed_stock_qty").asDouble()).isEqualTo(10.0);
        assertThat(proposal.at("/uom").asText()).isEqualTo("Conf");
        assertThat(proposal.at("/qty").asDouble()).isEqualTo(2.0);          // 10 Pz = 2 confezioni da 6
        assertThat(proposal.at("/amount").asDouble()).isEqualTo(24.0);

        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("item_code", item);
        choice.put("supplier", sup);
        choice.put("qty", 2);
        choice.put("uom", "Conf");
        JsonNode created = read(as(STAFF, post(API + "/purchase-proposals/orders").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("items", List.of(choice))))).andExpect(status().isCreated()));
        JsonNode po = getJson(API + "/purchase-orders/" + created.at("/purchase_orders/0").asText());
        assertThat(po.at("/status").asText()).isEqualTo("Draft");
        assertThat(po.at("/items/0/rate").asDouble()).isEqualTo(12.0);
        assertThat(po.at("/schedule_date").asText()).isEqualTo(LocalDate.now().plusDays(5).toString());
    }

    @Test
    void ilCommessoNonVedeFattureEScadenzario() throws Exception {
        as(STAFF, get(API + "/purchase-invoices")).andExpect(status().isForbidden());
        as(STAFF, get(API + "/reports/payables")).andExpect(status().isForbidden());
        as(STAFF, get(API + "/reports/to-receive")).andExpect(status().isOk());
    }

    // =====================================================================
    // aiuti
    // =====================================================================

    String supplier(String prefix, int days, boolean endOfMonth) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", prefix.toUpperCase() + "-" + s);
        body.put("supplier_name", prefix + " Srl " + s);
        body.put("fiscal_code", "RSSMRA80A01F205X");
        body.put("payment_days", days);
        body.put("payment_end_of_month", endOfMonth);
        return read(as(STAFF, post(API + "/suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated())).at("/name").asText();
    }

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

    void itemSupplier(String item, String supplier, String uom, Double price, String partNo) throws Exception {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("item_code", item);
        f.put("supplier", supplier);
        f.put("uom", uom);
        f.put("price", price);
        f.put("supplier_part_no", partNo);
        as(STAFF, put(API + "/item-suppliers").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(f))).andExpect(status().isOk());
    }

    static Map<String, Object> line(String item, double qty, Double rate) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("item_code", item);
        r.put("qty", qty);
        if (rate != null) r.put("rate", rate);
        return r;
    }

    JsonNode order(String supplier, List<Map<String, Object>> rows, boolean submit) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("supplier", supplier);
        body.put("set_warehouse", "Negozio");
        body.put("items", rows);
        return read(as(STAFF, post(API + "/purchase-orders?submit=" + submit).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated()));
    }

    /** Il modulo dall'ordine con la quantità della prima riga cambiata. */
    @SuppressWarnings("unchecked")
    Map<String, Object> formToMap(JsonNode form, Double firstQty, String ddt) {
        Map<String, Object> body = json.convertValue(form, Map.class);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) body.get("items");
        if (firstQty != null) rows.get(0).put("qty", firstQty);
        if (ddt != null) body.put("supplier_delivery_note", ddt);
        return body;
    }

    JsonNode receive(JsonNode form, Double firstQty, String ddt) throws Exception {
        return read(as(STAFF, post(API + "/purchase-receipts?submit=true").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(formToMap(form, firstQty, ddt)))).andExpect(status().isCreated()));
    }

    void putJson(String path, Object body) throws Exception {
        as(OWNER, put(path)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk());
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
        String url = POSTGRES.getJdbcUrl().replaceAll("/[^/?]+(\\?|$)", "/tenant_acquisti$1");
        try (var c = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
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
