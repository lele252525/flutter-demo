/*
 * Prove delle vendite: clienti, offerte, ordini con impegno della merce, DDT con scarico e resi,
 * fatture immediate, differite e note di credito, incassi, fattura elettronica. Le regole vengono
 * da ERPNext e dall'MVP "SGA".
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.TestTokens;
import it.appnegozi.shop.config.AppProperties;
import it.appnegozi.shop.config.SecurityConfig;
import it.appnegozi.shop.tenancy.TenantDatasource;
import it.appnegozi.shop.tenancy.TenantDirectory;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vendite e DDT con un PostgreSQL vero in Docker. */
@SpringBootTest(properties = {"AUTH_SERVICE_URL=http://localhost:1", "INTERNAL_API_KEY=test"})
@AutoConfigureMockMvc
class SellingTest {

    static final UUID SHOP = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000004");
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
    static final String API = "/api/manage/erp";

    static {
        POSTGRES.start();
        try (var c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var st = c.createStatement()) {
            st.execute("create database tenant_vendite");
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

    static final String OWNER = TestTokens.token(SHOP, "vendite", "OWNER");
    static final String STAFF = TestTokens.token(SHOP, "vendite", "STAFF");

    String s;

    @BeforeEach
    void shop() {
        when(directory.datasourceOf(any())).thenReturn(new TenantDatasource(SHOP, "vendite",
                "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/tenant_vendite",
                POSTGRES.getUsername(), POSTGRES.getPassword()));
        s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    // =====================================================================
    // clienti
    // =====================================================================

    @Test
    void clienteConDatiPerLaFatturaElettronica() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customer_name", "Ottica Bianchi " + s);
        body.put("tax_id", "12345678901");
        assertError(post(API + "/customers"), STAFF, body, "Partita IVA 12345678901 non valida");

        body.put("tax_id", vat());
        body.put("sdi_code", "UFABCD");
        assertError(post(API + "/customers"), STAFF, body, "Pubblica Amministrazione");

        body.put("sdi_code", "m5uxcr1");
        body.put("pincode", "2010");
        assertError(post(API + "/customers"), STAFF, body, "CAP: 5 cifre");

        body.put("pincode", "20100");
        body.put("payment_days", 60);
        body.put("payment_end_of_month", true);
        body.put("discount_pct", 5);
        JsonNode c = read(as(STAFF, json(post(API + "/customers"), body)).andExpect(status().isCreated()));
        assertThat(c.at("/name").asText()).startsWith("CLI-");
        assertThat(c.at("/sdi_code").asText()).isEqualTo("M5UXCR1");
        assertThat(c.at("/payment_terms").asText()).isEqualTo("60 gg data fattura fine mese");

        // un privato: nome e cognome servono nella fattura elettronica
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("individual", true);
        p.put("first_name", "Mario");
        p.put("fiscal_code", "RSSMRA80A01F205X");
        assertError(post(API + "/customers"), STAFF, p, "nome e cognome");
        p.put("last_name", "Rossi " + s);
        JsonNode priv = read(as(STAFF, json(post(API + "/customers"), p)).andExpect(status().isCreated()));
        assertThat(priv.at("/customer_name").asText()).isEqualTo("Mario Rossi " + s);
    }

    // =====================================================================
    // offerte e ordini
    // =====================================================================

    @Test
    void offertaAccettataDiventaOrdine() throws Exception {
        String cust = customer("Offerta", 10);
        String item = item("OFF", 4, 20, null);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customer", cust);
        body.put("items", List.of(line(item, 3, null)));
        JsonNode q = read(as(STAFF, json(post(API + "/quotations"), body)).andExpect(status().isCreated()));
        String name = q.at("/name").asText();
        // prezzo dell'articolo e sconto del cliente: 3 × 20 − 10 % = 54 + IVA 22 %
        assertThat(q.at("/items/0/rate").asDouble()).isEqualTo(20.0);
        assertThat(q.at("/items/0/discount_pct").asDouble()).isEqualTo(10.0);
        assertThat(q.at("/net_total").asDouble()).isEqualTo(54.0);
        assertThat(q.at("/grand_total").asDouble()).isEqualTo(65.88);

        assertThat(call(API + "/quotations/" + name + "/status", STAFF, Map.of("status", "Open")).at("/status").asText())
                .isEqualTo("Open");
        JsonNode o = read(as(STAFF, json(post(API + "/quotations/" + name + "/sales-order"), Map.of()))
                .andExpect(status().isCreated()));
        assertThat(o.at("/status").asText()).isEqualTo("Draft");
        assertThat(o.at("/quotation").asText()).isEqualTo(name);
        assertThat(o.at("/net_total").asDouble()).isEqualTo(54.0);
        assertThat(getJson(API + "/quotations/" + name).at("/status").asText()).isEqualTo("Ordered");

        // l'ordine in bozza si elimina e l'offerta torna inviata
        as(STAFF, delete(API + "/sales-orders/" + o.at("/name").asText())).andExpect(status().isNoContent());
        assertThat(getJson(API + "/quotations/" + name).at("/status").asText()).isEqualTo("Open");

        // rifiutata con il motivo
        JsonNode lost = call(API + "/quotations/" + name + "/status", STAFF, Map.of("status", "Lost", "reason", "Prezzo"));
        assertThat(lost.at("/lost_reason").asText()).isEqualTo("Prezzo");
        assertError(post(API + "/quotations/" + name + "/sales-order"), STAFF, Map.of(), "rifiutata");
    }

    @Test
    void ordineImpegnaLaMerceEDdtParziali() throws Exception {
        String cust = customer("Parziali", 0);
        String item = item("PAR", 4, 10, null);
        receipt(item, 10, 4);
        JsonNode o = order(cust, List.of(line(item, 6, null)), true);
        String on = o.at("/name").asText();
        assertThat(o.at("/status").asText()).isEqualTo("To Deliver and Bill");
        assertThat(bin(item, "reserved_qty")).isEqualTo(6.0);
        assertThat(bin(item, "projected_qty")).isEqualTo(4.0);

        // primo DDT: 4 pezzi
        JsonNode draft = read(as(STAFF, json(post(API + "/sales-orders/" + on + "/delivery-note"), Map.of()))
                .andExpect(status().isCreated()));
        assertThat(draft.at("/name").asText()).startsWith("BOZZA-DDT-");
        assertThat(draft.at("/items/0/qty").asDouble()).isEqualTo(6.0);
        Map<String, Object> form = formOf(draft);
        rows(form).get(0).put("qty", 4);
        form.put("transport_by", "Vettore");
        assertError(put(API + "/delivery-notes/" + draft.at("/name").asText()), STAFF, form, "indica il vettore");
        form.put("carrier", "Corriere Veloce");
        form.put("packages", 2);
        form.put("gross_weight", 3.5);
        form.put("goods_appearance", "Scatole");
        JsonNode ddt = read(as(STAFF, json(put(API + "/delivery-notes/" + draft.at("/name").asText() + "?submit=true"),
                form)).andExpect(status().isOk()));
        assertThat(ddt.at("/name").asText()).matches("DDT-\\d{4}-\\d{5}");
        assertThat(ddt.at("/status").asText()).isEqualTo("To Bill");
        // vuoto nel modulo: l'ora d'inizio del trasporto la mette l'emissione
        assertThat(ddt.path("transport_start").isString()).isTrue();
        assertThat(ddt.at("/stock_entry").asText()).startsWith("MAT-STE-");
        assertThat(ddt.at("/items/0/incoming_rate").asDouble()).isEqualTo(4.0);
        assertThat(ddt.at("/total_cost").asDouble()).isEqualTo(16.0);
        assertThat(stock(item)).isEqualTo(6.0);
        assertThat(bin(item, "reserved_qty")).isEqualTo(2.0);
        JsonNode after = getJson(API + "/sales-orders/" + on);
        assertThat(after.at("/items/0/delivered_qty").asDouble()).isEqualTo(4.0);
        assertThat(after.at("/per_delivered").asDouble()).isEqualTo(66.67);
        assertThat(after.at("/status").asText()).isEqualTo("To Deliver and Bill");

        // il movimento del DDT non si annulla dal magazzino
        assertError(post(API + "/stock-entries/" + ddt.at("/stock_entry").asText() + "/cancel"), OWNER, Map.of(),
                "si riapre o si annulla da lì");

        // secondo DDT: 3 è troppo (ne restano 2)
        JsonNode second = read(as(STAFF, json(post(API + "/delivery-notes/from-orders"), Map.of("orders", List.of(on))))
                .andExpect(status().isCreated()));
        assertThat(second.at("/items/0/qty").asDouble()).isEqualTo(2.0);
        Map<String, Object> f2 = formOf(second);
        rows(f2).get(0).put("qty", 3);
        assertError(put(API + "/delivery-notes/" + second.at("/name").asText() + "?submit=true"), STAFF, f2,
                "chiede ancora 2 Pz");
        rows(f2).get(0).put("qty", 2);
        as(STAFF, json(put(API + "/delivery-notes/" + second.at("/name").asText() + "?submit=true"), f2))
                .andExpect(status().isOk());
        JsonNode done = getJson(API + "/sales-orders/" + on);
        assertThat(done.at("/status").asText()).isEqualTo("To Bill");
        assertThat(done.at("/per_delivered").asDouble()).isEqualTo(100.0);
        assertThat(bin(item, "reserved_qty")).isEqualTo(0.0);
        JsonNode list = getJson(API + "/delivery-notes?customer=" + cust);
        assertThat(list.size()).isEqualTo(2);
        assertThat(list.at("/0/status").asText()).isEqualTo("To Bill");
        assertThat(list.at("/1/status").asText()).isEqualTo("To Bill");
    }

    @Test
    void numerazioneDeiDdtSenzaBuchi() throws Exception {
        String cust = customer("Numeri", 0);
        String item = item("NUM", 2, 5, null);
        receipt(item, 10, 2);
        // una bozza eliminata non consuma numeri
        JsonNode d1 = deliveryNote(cust, List.of(line(item, 1, null)), false);
        as(STAFF, delete(API + "/delivery-notes/" + d1.at("/name").asText())).andExpect(status().isNoContent());

        JsonNode d2 = deliveryNote(cust, List.of(line(item, 2, null)), true);
        String number = d2.at("/name").asText();
        assertThat(stock(item)).isEqualTo(8.0);
        // riaperta: torna in bozza con il suo numero e la merce rientra
        JsonNode reopened = call(API + "/delivery-notes/" + number + "/reopen", OWNER, Map.of());
        assertThat(reopened.at("/name").asText()).isEqualTo(number);
        assertThat(reopened.at("/status").asText()).isEqualTo("Draft");
        assertThat(stock(item)).isEqualTo(10.0);
        assertError(delete(API + "/delivery-notes/" + number), STAFF, null, "si annulla");
        // il commesso non riapre né annulla
        as(STAFF, post(API + "/delivery-notes/" + number + "/cancel")).andExpect(status().isForbidden());
        JsonNode resubmitted = call(API + "/delivery-notes/" + number + "/submit", STAFF, Map.of());
        assertThat(resubmitted.at("/name").asText()).isEqualTo(number);
        assertThat(stock(item)).isEqualTo(8.0);
        JsonNode cancelled = call(API + "/delivery-notes/" + number + "/cancel", OWNER, Map.of());
        assertThat(cancelled.at("/status").asText()).isEqualTo("Cancelled");
        assertThat(stock(item)).isEqualTo(10.0);

        // causale non fatturabile: evaso subito, niente da fatturare
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("transport_reason", "Conto visione");
        JsonNode visione = deliveryNote(cust, List.of(line(item, 1, null)), true, extra);
        assertThat(visione.at("/status").asText()).isEqualTo("Completed");
        assertThat(visione.at("/billable").asBoolean()).isFalse();
    }

    @Test
    void resoDelClienteRientraAlCosto() throws Exception {
        String cust = customer("Reso", 0);
        String item = item("RES", 3, 9, null);
        receipt(item, 5, 3);
        JsonNode d = deliveryNote(cust, List.of(line(item, 4, null)), true);
        String dn = d.at("/name").asText();
        assertThat(stock(item)).isEqualTo(1.0);

        JsonNode ret = read(as(STAFF, json(post(API + "/delivery-notes/" + dn + "/return"), Map.of()))
                .andExpect(status().isCreated()));
        assertThat(ret.at("/is_return").asBoolean()).isTrue();
        assertThat(ret.at("/items/0/qty").asDouble()).isEqualTo(4.0);
        Map<String, Object> f = formOf(ret);
        rows(f).get(0).put("qty", 5);
        assertError(put(API + "/delivery-notes/" + ret.at("/name").asText()), STAFF, f, "al massimo 4");
        rows(f).get(0).put("qty", 1);
        JsonNode done = read(as(STAFF, json(put(API + "/delivery-notes/" + ret.at("/name").asText() + "?submit=true"), f))
                .andExpect(status().isOk()));
        assertThat(done.at("/status").asText()).isEqualTo("Completed");
        assertThat(stock(item)).isEqualTo(2.0);
        assertThat(Double.parseDouble(query("select stock_value from bin where item_code = '" + item + "'"))).isEqualTo(6.0);
        JsonNode original = getJson(API + "/delivery-notes/" + dn);
        assertThat(original.at("/items/0/returned_qty").asDouble()).isEqualTo(1.0);
        assertThat(original.at("/items/0/to_bill_qty").asDouble()).isEqualTo(3.0);
        // con un reso emesso il DDT non si riapre
        assertError(post(API + "/delivery-notes/" + dn + "/reopen"), OWNER, Map.of(), "annulla prima il reso");
    }

    @Test
    void ilDdtSceglieILottiChePrimaScadono() throws Exception {
        String cust = customer("Lotti", 0);
        String item = item("FEF", 1, 3, Map.of("has_batch_no", true, "has_expiry_date", true));
        receiptBatch(item, 2, 1, "A-" + s, LocalDate.now().plusMonths(6));
        receiptBatch(item, 5, 2, "B-" + s, LocalDate.now().plusMonths(2));
        JsonNode d = deliveryNote(cust, List.of(line(item, 6, null)), true);
        // prima il lotto B (scade prima), poi 1 del lotto A
        assertThat(d.at("/items/0/batch_detail").asText()).isEqualTo("B-" + s + "=5;A-" + s + "=1");
        // il costo segue la valorizzazione FIFO dell'articolo (non del lotto): 2 a 1 € + 4 a 2 €
        assertThat(d.at("/total_cost").asDouble()).isEqualTo(10.0);
        assertThat(d.at("/items/0/incoming_rate").asDouble()).isEqualTo(1.666667);
    }

    // =====================================================================
    // fatture
    // =====================================================================

    @Test
    void fatturaDifferitaDaiDdtConNotaDiCreditoEIncassi() throws Exception {
        company();
        String cust = customer("Differita", 0);
        String item = item("DIF", 6, 50, null);
        receipt(item, 10, 6);
        String on = order(cust, List.of(line(item, 5, null)), true).at("/name").asText();
        JsonNode d1 = read(as(STAFF, json(post(API + "/sales-orders/" + on + "/delivery-note"), Map.of())));
        Map<String, Object> f1 = formOf(d1);
        rows(f1).get(0).put("qty", 3);
        String dn1 = read(as(STAFF, json(put(API + "/delivery-notes/" + d1.at("/name").asText() + "?submit=true"), f1)))
                .at("/name").asText();
        String dn2 = read(as(STAFF, json(post(API + "/sales-orders/" + on + "/delivery-note"), Map.of())))
                .at("/name").asText();
        dn2 = call(API + "/delivery-notes/" + dn2 + "/submit", STAFF, Map.of()).at("/name").asText();

        // il commesso non fattura
        as(STAFF, json(post(API + "/sales-invoices/from-delivery-notes"), Map.of("delivery_notes", List.of(dn1))))
                .andExpect(status().isForbidden());
        JsonNode inv = read(as(OWNER, json(post(API + "/sales-invoices/from-delivery-notes"),
                Map.of("delivery_notes", List.of(dn1, dn2)))).andExpect(status().isCreated()));
        String draft = inv.at("/name").asText();
        assertThat(inv.at("/document_type").asText()).isEqualTo("TD24");
        // il riferimento d'ordine del cliente passa dall'ordine alla differita
        assertThat(inv.at("/customer_po").asText()).isEqualTo("ord. 45");
        assertThat(inv.at("/items").size()).isEqualTo(2);
        assertThat(inv.at("/net_total").asDouble()).isEqualTo(250.0);
        assertThat(inv.at("/grand_total").asDouble()).isEqualTo(305.0);
        // lo stesso DDT non entra in due fatture
        assertError(post(API + "/sales-invoices/from-delivery-notes"), OWNER, Map.of("delivery_notes", List.of(dn1)),
                "restano da fatturare 0");

        JsonNode sub = call(API + "/sales-invoices/" + draft + "/submit", OWNER, Map.of());
        String ft = sub.at("/name").asText();
        assertThat(ft).matches("FT-\\d{4}-\\d{5}");
        assertThat(sub.at("/outstanding_amount").asDouble()).isEqualTo(305.0);
        assertThat(sub.at("/total_cost").asDouble()).isEqualTo(30.0);
        assertThat(sub.at("/margin").asDouble()).isEqualTo(220.0);
        assertThat(getJson(API + "/delivery-notes/" + dn1).at("/status").asText()).isEqualTo("Completed");
        assertThat(getJson(API + "/sales-orders/" + on).at("/status").asText()).isEqualTo("Completed");
        // un DDT fatturato non si riapre
        assertError(post(API + "/delivery-notes/" + dn1 + "/reopen"), OWNER, Map.of(), "è nella fattura " + ft);

        // fattura elettronica
        String xml = as(OWNER, get(API + "/sales-invoices/" + ft + "/xml")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(xml).contains("<TipoDocumento>TD24</TipoDocumento>", "<Numero>" + ft + "</Numero>",
                "<NumeroDDT>" + dn1 + "</NumeroDDT>", "<RiferimentoNumeroLinea>2</RiferimentoNumeroLinea>",
                "<DatiOrdineAcquisto>", "<IdDocumento>ord. 45</IdDocumento>",
                "<ImportoTotaleDocumento>305.00</ImportoTotaleDocumento>", "<ModalitaPagamento>MP05</ModalitaPagamento>",
                "<FormatoTrasmissione>FPR12</FormatoTrasmissione>", "<EsigibilitaIVA>I</EsigibilitaIVA>");

        // incasso parziale e nota di credito per un pezzo
        JsonNode paid = call(API + "/sales-invoices/" + ft + "/payments", OWNER, Map.of("amount", 100));
        assertThat(paid.at("/outstanding_amount").asDouble()).isEqualTo(205.0);
        assertError(post(API + "/sales-invoices/" + ft + "/payments"), OWNER, Map.of("amount", 300),
                "restano da incassare 205,00");
        assertError(post(API + "/sales-invoices/" + ft + "/reopen"), OWNER, Map.of(), "ci sono incassi");

        JsonNode nc = read(as(OWNER, json(post(API + "/sales-invoices/" + ft + "/credit-note"), Map.of()))
                .andExpect(status().isCreated()));
        Map<String, Object> ncForm = formOf(nc);
        List<Map<String, Object>> ncRows = rows(ncForm);
        ncRows.get(0).put("qty", 1);
        ncForm.put("items", List.of(ncRows.get(0)));
        as(OWNER, json(put(API + "/sales-invoices/" + nc.at("/name").asText()), ncForm)).andExpect(status().isOk());
        JsonNode ncDone = call(API + "/sales-invoices/" + nc.at("/name").asText() + "/submit", OWNER, Map.of());
        assertThat(ncDone.at("/name").asText()).matches("NC-\\d{4}-\\d{5}");
        assertThat(ncDone.at("/grand_total").asDouble()).isEqualTo(61.0);
        assertThat(getJson(API + "/sales-invoices/" + ft, OWNER).at("/outstanding_amount").asDouble()).isEqualTo(144.0);
        String ncXml = as(OWNER, get(API + "/sales-invoices/" + ncDone.at("/name").asText() + "/xml"))
                .andReturn().getResponse().getContentAsString();
        assertThat(ncXml).contains("<TipoDocumento>TD04</TipoDocumento>", "<IdDocumento>" + ft + "</IdDocumento>")
                .doesNotContain("DatiPagamento");

        // scadenzario: la fattura scade a fine mese successivo? qui il cliente paga a vista
        JsonNode rec = getJson(API + "/selling/receivables?customer=" + cust, OWNER);
        assertThat(rec.at("/0/outstanding_amount").asDouble()).isEqualTo(144.0);
        // inviata allo SDI: non si riapre più
        call(API + "/sales-invoices/" + ncDone.at("/name").asText() + "/sent", OWNER, Map.of("sent", true));
        assertError(post(API + "/sales-invoices/" + ncDone.at("/name").asText() + "/reopen"), OWNER, Map.of(),
                "inviata allo SDI");
    }

    @Test
    void fatturaAccompagnatoriaScaricaIlMagazzino() throws Exception {
        company();
        String cust = customer("Accompagnatoria", 0);
        String item = item("ACC", 2, 15, null);
        receipt(item, 5, 2);
        String on = order(cust, List.of(line(item, 3, null)), true).at("/name").asText();
        JsonNode inv = read(as(OWNER, json(post(API + "/sales-orders/" + on + "/invoice"), Map.of()))
                .andExpect(status().isCreated()));
        assertThat(inv.at("/update_stock").asBoolean()).isTrue();
        JsonNode sub = call(API + "/sales-invoices/" + inv.at("/name").asText() + "/submit", OWNER, Map.of());
        String ft = sub.at("/name").asText();
        assertThat(sub.at("/stock_entry").asText()).startsWith("MAT-STE-");
        assertThat(stock(item)).isEqualTo(2.0);
        assertThat(getJson(API + "/sales-orders/" + on).at("/status").asText()).isEqualTo("Completed");

        // riaperta (non inviata, senza incassi): la merce rientra e l'ordine torna da evadere
        call(API + "/sales-invoices/" + ft + "/reopen", OWNER, Map.of());
        assertThat(stock(item)).isEqualTo(5.0);
        assertThat(getJson(API + "/sales-orders/" + on).at("/status").asText()).isEqualTo("To Deliver and Bill");
        JsonNode cancelled = call(API + "/sales-invoices/" + ft + "/cancel", OWNER, Map.of());
        assertThat(cancelled.at("/status").asText()).isEqualTo("Cancelled");
    }

    @Test
    void fattureInOrdineDiDataEDatiObbligatori() throws Exception {
        company();
        String cust = customer("Cronologia", 0);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("description", "Montaggio lenti");
        row.put("qty", 1);
        row.put("rate", 40);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customer", cust);
        body.put("items", List.of(row));
        JsonNode today = read(as(OWNER, json(post(API + "/sales-invoices"), body)).andExpect(status().isCreated()));
        post(API + "/sales-invoices/" + today.at("/name").asText() + "/submit", OWNER, Map.of());

        body.put("posting_date", LocalDate.now().minusDays(3).toString());
        JsonNode old = read(as(OWNER, json(post(API + "/sales-invoices"), body)).andExpect(status().isCreated()));
        assertError(post(API + "/sales-invoices/" + old.at("/name").asText() + "/submit"), OWNER, Map.of(),
                "in ordine di data");
        as(OWNER, delete(API + "/sales-invoices/" + old.at("/name").asText())).andExpect(status().isNoContent());

        // operazione esente sopra 77,47 €: bollo virtuale
        row.put("rate", 100);
        row.put("vat_rate", 0);
        body.put("posting_date", null);
        assertError(post(API + "/sales-invoices"), OWNER, body, "indica la natura IVA");
        row.put("vat_nature", "N4");
        JsonNode exempt = read(as(OWNER, json(post(API + "/sales-invoices"), body)).andExpect(status().isCreated()));
        assertThat(exempt.at("/stamp_duty").asDouble()).isEqualTo(2.0);
        assertThat(exempt.at("/total_taxes").asDouble()).isEqualTo(0.0);

        // cliente senza indirizzo: la fattura elettronica non si emette
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("customer_name", "Senza Indirizzo " + s);
        c.put("tax_id", vat());
        String bare = read(as(STAFF, json(post(API + "/customers"), c)).andExpect(status().isCreated()))
                .at("/name").asText();
        body.put("customer", bare);
        JsonNode inv = read(as(OWNER, json(post(API + "/sales-invoices"), body)).andExpect(status().isCreated()));
        assertError(post(API + "/sales-invoices/" + inv.at("/name").asText() + "/submit"), OWNER, Map.of(),
                "indirizzo, comune, CAP");
    }

    @Test
    void ilCommessoNonVedeFattureECrediti() throws Exception {
        as(STAFF, get(API + "/sales-invoices")).andExpect(status().isForbidden());
        as(STAFF, get(API + "/selling/receivables")).andExpect(status().isForbidden());
        as(STAFF, json(put(API + "/company"), Map.of("company_name", "X"))).andExpect(status().isForbidden());
        JsonNode overview = getJson(API + "/selling/overview");
        assertThat(overview.at("/receivable").asDouble()).isZero();
        assertThat(getJson(API + "/selling/overview", OWNER).has("month_sales")).isTrue();
    }

    // =====================================================================
    // appoggi
    // =====================================================================

    /** Una partita IVA italiana valida (cifra di controllo calcolata). */
    static String vat() {
        int[] d = new int[11];
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) d[i] = r.nextInt(10);
        d[0] = 1 + r.nextInt(9);
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            int v = d[i];
            if (i % 2 == 1) {
                v *= 2;
                if (v > 9) v -= 9;
            }
            sum += v;
        }
        d[10] = (10 - sum % 10) % 10;
        StringBuilder b = new StringBuilder();
        for (int v : d) b.append(v);
        return b.toString();
    }

    void company() throws Exception {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("company_name", "Ottica Prova Srl");
        c.put("tax_id", "01234567897");
        c.put("address_line", "Via Roma 1");
        c.put("pincode", "20100");
        c.put("city", "Milano");
        c.put("province", "MI");
        c.put("iban", "IT60 X054 2811 1010 0000 0123 456");
        as(OWNER, json(put(API + "/company"), c)).andExpect(status().isOk());
    }

    String customer(String prefix, double discount) throws Exception {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("customer_name", prefix + " " + s);
        c.put("tax_id", vat());
        c.put("address_line", "Via Verdi 3");
        c.put("pincode", "10100");
        c.put("city", "Torino");
        c.put("province", "TO");
        c.put("discount_pct", discount);
        return read(as(STAFF, json(post(API + "/customers"), c)).andExpect(status().isCreated())).at("/name").asText();
    }

    String item(String prefix, double cost, double price, Map<String, Object> extra) throws Exception {
        String code = prefix + "-" + s;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item_code", code);
        body.put("item_name", "Articolo " + code);
        body.put("valuation_rate", cost);
        body.put("standard_rate", price);
        if (extra != null) body.putAll(extra);
        as(OWNER, json(post(API + "/items"), body)).andExpect(status().isCreated());
        return code;
    }

    void receipt(String item, double qty, double rate) throws Exception {
        receiptBatch(item, qty, rate, null, null);
    }

    void receiptBatch(String item, double qty, double rate, String batch, LocalDate expiry) throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("item_code", item);
        row.put("qty", qty);
        row.put("basic_rate", rate);
        if (batch != null) row.put("batch_no", batch);
        if (expiry != null) row.put("expiry_date", expiry.toString());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("purpose", "Material Receipt");
        body.put("to_warehouse", "Negozio");
        body.put("items", List.of(row));
        as(STAFF, json(post(API + "/stock-entries?submit=true"), body)).andExpect(status().isCreated());
    }

    static Map<String, Object> line(String item, double qty, Double rate) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("item_code", item);
        r.put("qty", qty);
        if (rate != null) r.put("rate", rate);
        return r;
    }

    JsonNode order(String customer, List<Map<String, Object>> rows, boolean submit) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customer", customer);
        body.put("set_warehouse", "Negozio");
        body.put("customer_po", "ord. 45");
        body.put("items", rows);
        return read(as(STAFF, json(post(API + "/sales-orders?submit=" + submit), body)).andExpect(status().isCreated()));
    }

    JsonNode deliveryNote(String customer, List<Map<String, Object>> rows, boolean submit) throws Exception {
        return deliveryNote(customer, rows, submit, Map.of());
    }

    JsonNode deliveryNote(String customer, List<Map<String, Object>> rows, boolean submit, Map<String, Object> extra)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>(extra);
        body.put("customer", customer);
        body.put("set_warehouse", "Negozio");
        body.put("items", rows);
        return read(as(STAFF, json(post(API + "/delivery-notes?submit=" + submit), body)).andExpect(status().isCreated()));
    }

    /** Il documento letto come modulo da rimandare (le righe con i loro collegamenti). */
    @SuppressWarnings("unchecked")
    Map<String, Object> formOf(JsonNode doc) {
        return json.convertValue(doc, Map.class);
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> rows(Map<String, Object> form) {
        return (List<Map<String, Object>>) form.get("items");
    }

    double stock(String item) throws Exception {
        String v = query("select coalesce(sum(actual_qty), 0) from bin where item_code = '" + item + "'");
        return v == null ? 0 : Double.parseDouble(v);
    }

    double bin(String item, String column) throws Exception {
        String v = query("select " + column + " from bin where item_code = '" + item + "' and warehouse = 'Negozio'");
        return v == null ? 0 : Double.parseDouble(v);
    }

    static String query(String sql) throws Exception {
        String url = POSTGRES.getJdbcUrl().replaceAll("/[^/?]+(\\?|$)", "/tenant_vendite$1");
        try (var c = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             var st = c.createStatement(); var rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    JsonNode call(String path, String token, Object body) throws Exception {
        return read(as(token, json(post(path), body)).andExpect(status().is2xxSuccessful()));
    }

    void assertError(MockHttpServletRequestBuilder request, String token, Object body, String text) throws Exception {
        ResultActions result = as(token, body == null ? request : json(request, body));
        JsonNode response = read(result.andExpect(status().is4xxClientError()));
        assertThat(response.at("/message").asText()).contains(text);
    }

    JsonNode getJson(String path) throws Exception {
        return getJson(path, STAFF);
    }

    JsonNode getJson(String path, String token) throws Exception {
        return read(as(token, get(path)).andExpect(status().isOk()));
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
