/*
 * Adattato da FatturaPaXmlBuilder dell'MVP "SGA" (formato FatturaPA FPR12, specifiche tecniche
 * dell'Agenzia delle Entrate, versione 1.2). Distribuito con il resto del backend sotto licenza
 * GNU GPL v3, vedi backend/LICENSE.
 * Modificato: dati letti dai documenti di vendita di questo gestionale (azienda, cliente,
 * fattura immediata, differita con i riferimenti ai DDT, nota di credito con la fattura collegata).
 */
package it.appnegozi.shop.erp.selling;

import it.appnegozi.shop.erp.core.ValidationError;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Il file XML della fattura elettronica da trasmettere allo SDI. */
@Component
public class FatturaPaXml {

    private static final String NS = "http://ivaservizi.agenziaentrate.gov.it/docs/xsd/fatture/v1.2";

    /** Codici FatturaPA delle modalità di pagamento per gli incassi (ModalitaPagamento). */
    private final CompanyService companies;
    private final CustomerService customers;

    public FatturaPaXml(CompanyService companies, CustomerService customers) {
        this.companies = companies;
        this.customers = customers;
    }

    /** {@code progressive}: il progressivo d'invio (5 caratteri) del nome del file. */
    public String build(SalesInvoice inv, String progressive, SalesInvoice original) {
        if (!inv.submitted() && !SalesInvoice.CANCELLED.equals(inv.status())) {
            throw new ValidationError("Il file XML si genera per le fatture emesse");
        }
        Company co = companies.get();
        Customer cu = customers.get(inv.customer());
        boolean foreign = !"IT".equals(cu.country());

        Xml x = new Xml();
        x.raw("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        x.raw("<p:FatturaElettronica versione=\"FPR12\" xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\" "
                + "xmlns:p=\"" + NS + "\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" "
                + "xsi:schemaLocation=\"" + NS + " http://www.fatturapa.gov.it/export/fatturazione/sdi/fatturapa/v1.2/"
                + "Schema_del_file_xml_FatturaPA_versione_1.2.xsd\">\n");

        // ---------- header ----------
        x.open("FatturaElettronicaHeader");
        x.open("DatiTrasmissione");
        x.open("IdTrasmittente");
        x.el("IdPaese", "IT");
        x.el("IdCodice", co.fiscalCode() != null ? co.fiscalCode() : co.taxId());
        x.close("IdTrasmittente");
        x.el("ProgressivoInvio", progressive);
        x.el("FormatoTrasmissione", "FPR12");
        String recipient = foreign ? "XXXXXXX" : cu.sdiCode();
        x.el("CodiceDestinatario", recipient);
        if (co.phone() != null || co.email() != null) {
            x.open("ContattiTrasmittente");
            x.opt("Telefono", cut(co.phone(), 12));
            x.opt("Email", cut(co.email(), 256));
            x.close("ContattiTrasmittente");
        }
        if ("0000000".equals(recipient) && cu.pec() != null) {
            x.el("PECDestinatario", cu.pec());
        }
        x.close("DatiTrasmissione");

        x.open("CedentePrestatore");
        x.open("DatiAnagrafici");
        x.open("IdFiscaleIVA");
        x.el("IdPaese", co.country());
        x.el("IdCodice", co.taxId());
        x.close("IdFiscaleIVA");
        x.opt("CodiceFiscale", co.fiscalCode());
        x.open("Anagrafica");
        x.el("Denominazione", cut(co.companyName(), 80));
        x.close("Anagrafica");
        x.el("RegimeFiscale", co.taxRegime());
        x.close("DatiAnagrafici");
        sede(x, co.addressLine(), co.pincode(), co.city(), co.province(), co.country());
        if (co.reaOffice() != null && co.reaNumber() != null) {
            x.open("IscrizioneREA");
            x.el("Ufficio", co.reaOffice());
            x.el("NumeroREA", co.reaNumber());
            x.el("StatoLiquidazione", "LN");
            x.close("IscrizioneREA");
        }
        if (co.phone() != null || co.email() != null) {
            x.open("Contatti");
            x.opt("Telefono", cut(co.phone(), 12));
            x.opt("Email", cut(co.email(), 256));
            x.close("Contatti");
        }
        x.close("CedentePrestatore");

        x.open("CessionarioCommittente");
        x.open("DatiAnagrafici");
        if (cu.taxId() != null) {
            x.open("IdFiscaleIVA");
            x.el("IdPaese", cu.country());
            x.el("IdCodice", cu.taxId());
            x.close("IdFiscaleIVA");
        }
        if (!foreign) x.opt("CodiceFiscale", cu.fiscalCode());
        x.open("Anagrafica");
        if (cu.individual() && cu.taxId() == null) {
            x.el("Nome", cut(cu.firstName(), 60));
            x.el("Cognome", cut(cu.lastName(), 60));
        } else {
            x.el("Denominazione", cut(cu.customerName(), 80));
        }
        x.close("Anagrafica");
        x.close("DatiAnagrafici");
        sede(x, cu.addressLine(), foreign ? "00000" : cu.pincode(), cu.city(), foreign ? null : cu.province(),
                cu.country());
        x.close("CessionarioCommittente");
        x.close("FatturaElettronicaHeader");

        // ---------- body ----------
        x.open("FatturaElettronicaBody");
        x.open("DatiGenerali");
        x.open("DatiGeneraliDocumento");
        x.el("TipoDocumento", inv.documentType());
        x.el("Divisa", "EUR");
        x.el("Data", inv.postingDate().toString());
        x.el("Numero", inv.name());
        if (inv.stampDuty() > 0) {
            x.open("DatiBollo");
            x.el("BolloVirtuale", "SI");
            x.el("ImportoBollo", money(inv.stampDuty()));
            x.close("DatiBollo");
        }
        x.el("ImportoTotaleDocumento", money(inv.grandTotal()));
        if (inv.remarks() != null) {
            String text = inv.remarks().replaceAll("\\s+", " ").strip();
            for (int i = 0; i < text.length(); i += 200) {
                x.el("Causale", text.substring(i, Math.min(text.length(), i + 200)));
            }
        }
        x.close("DatiGeneraliDocumento");
        if (inv.customerPo() != null) {
            x.open("DatiOrdineAcquisto");
            x.el("IdDocumento", cut(inv.customerPo(), 20));
            x.close("DatiOrdineAcquisto");
        }
        if (original != null) {
            x.open("DatiFattureCollegate");
            x.el("IdDocumento", original.name());
            x.el("Data", original.postingDate().toString());
            x.close("DatiFattureCollegate");
        }
        // DatiDDT: un blocco per DDT con i numeri delle righe che lo richiamano
        Map<String, List<Integer>> ddtLines = new LinkedHashMap<>();
        Map<String, LocalDate> ddtDates = new LinkedHashMap<>();
        if (!inv.creditNote()) {
            for (SalesInvoice.Item i : inv.items()) {
                if (i.deliveryNote() != null) {
                    ddtLines.computeIfAbsent(i.deliveryNote(), k -> new ArrayList<>()).add(i.idx());
                    ddtDates.put(i.deliveryNote(), i.ddtDate());
                }
            }
        }
        for (var e : ddtLines.entrySet()) {
            x.open("DatiDDT");
            x.el("NumeroDDT", cut(e.getKey(), 20));
            x.el("DataDDT", ddtDates.get(e.getKey()).toString());
            if (ddtLines.size() > 1) {
                for (Integer n : e.getValue()) x.el("RiferimentoNumeroLinea", String.valueOf(n));
            }
            x.close("DatiDDT");
        }
        x.close("DatiGenerali");

        x.open("DatiBeniServizi");
        for (SalesInvoice.Item i : inv.items()) {
            x.open("DettaglioLinee");
            x.el("NumeroLinea", String.valueOf(i.idx()));
            if (i.itemCode() != null) {
                x.open("CodiceArticolo");
                x.el("CodiceTipo", "INTERNO");
                x.el("CodiceValore", cut(i.itemCode(), 35));
                x.close("CodiceArticolo");
            }
            x.el("Descrizione", cut(i.description(), 1000));
            x.el("Quantita", decimal(i.qty(), 2, 8));
            x.opt("UnitaMisura", cut(i.uom(), 10));
            x.el("PrezzoUnitario", decimal(i.rate(), 2, 8));
            if (i.discountPct() > 0) {
                x.open("ScontoMaggiorazione");
                x.el("Tipo", "SC");
                x.el("Percentuale", decimal(i.discountPct(), 2, 2));
                x.close("ScontoMaggiorazione");
            }
            x.el("PrezzoTotale", decimal(i.amount(), 2, 8));
            x.el("AliquotaIVA", money(i.vatRate()));
            x.opt("Natura", i.vatNature());
            x.close("DettaglioLinee");
        }
        for (Vat.Line l : inv.vatSummary()) {
            x.open("DatiRiepilogo");
            x.el("AliquotaIVA", money(l.vatRate()));
            x.opt("Natura", l.vatNature());
            x.el("ImponibileImporto", money(l.taxable()));
            x.el("Imposta", money(l.tax()));
            if (l.vatNature() == null) {
                x.el("EsigibilitaIVA", "I");
            } else {
                x.el("RiferimentoNormativo", cut(Vat.legalReference(l.vatNature()), 100));
            }
            x.close("DatiRiepilogo");
        }
        x.close("DatiBeniServizi");

        if (!inv.creditNote()) {
            x.open("DatiPagamento");
            x.el("CondizioniPagamento", "TP02");
            x.open("DettaglioPagamento");
            x.el("ModalitaPagamento", inv.paymentMode());
            x.el("DataScadenzaPagamento", inv.dueDate().toString());
            x.el("ImportoPagamento", money(inv.grandTotal()));
            if ("MP05".equals(inv.paymentMode()) && co.iban() != null) {
                x.el("IBAN", co.iban());
            }
            x.close("DettaglioPagamento");
            x.close("DatiPagamento");
        }
        x.close("FatturaElettronicaBody");
        x.raw("</p:FatturaElettronica>\n");
        return x.toString();
    }

    private static void sede(Xml x, String address, String cap, String city, String province, String country) {
        x.open("Sede");
        x.el("Indirizzo", cut(address, 60));
        x.el("CAP", cap);
        x.el("Comune", cut(city, 60));
        x.opt("Provincia", province);
        x.el("Nazione", country);
        x.close("Sede");
    }

    static String money(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** Numero con almeno {@code min} e al massimo {@code max} decimali. */
    static String decimal(double v, int min, int max) {
        BigDecimal b = BigDecimal.valueOf(v).setScale(max, RoundingMode.HALF_UP).stripTrailingZeros();
        if (b.scale() < min) b = b.setScale(min, RoundingMode.UNNECESSARY);
        return b.toPlainString();
    }

    private static String cut(String s, int max) {
        if (s == null) return null;
        String v = s.strip();
        return v.length() > max ? v.substring(0, max) : v;
    }

    /** Scrittura indentata con l'escape dei caratteri speciali. */
    private static final class Xml {
        private final StringBuilder b = new StringBuilder();
        private int depth = 1;

        void raw(String s) {
            b.append(s);
        }

        void open(String tag) {
            b.append("  ".repeat(depth)).append('<').append(tag).append(">\n");
            depth++;
        }

        void close(String tag) {
            depth--;
            b.append("  ".repeat(depth)).append("</").append(tag).append(">\n");
        }

        void el(String tag, String value) {
            if (value == null) {
                throw new ValidationError("Nella fattura elettronica manca il dato " + tag);
            }
            b.append("  ".repeat(depth)).append('<').append(tag).append('>').append(escape(value))
                    .append("</").append(tag).append(">\n");
        }

        void opt(String tag, String value) {
            if (value != null && !value.isBlank()) el(tag, value);
        }

        private static String escape(String s) {
            StringBuilder o = new StringBuilder(s.length());
            for (char c : s.toCharArray()) {
                switch (c) {
                    case '&' -> o.append("&amp;");
                    case '<' -> o.append("&lt;");
                    case '>' -> o.append("&gt;");
                    case '"' -> o.append("&quot;");
                    case '\'' -> o.append("&apos;");
                    default -> {
                        // FatturaPA accetta solo il set Latin (Basic Latin e Latin-1 Supplement)
                        if (c >= 0x20 && c <= 0xFF || c == '\n') o.append(c);
                        else if (c == '€') o.append("EUR");
                        else if (c == '’' || c == '‘') o.append('\'');
                        else if (c == '“' || c == '”') o.append("&quot;");
                        else if (c == '–' || c == '—') o.append('-');
                        else o.append('?');
                    }
                }
            }
            return o.toString();
        }

        @Override
        public String toString() {
            return b.toString();
        }
    }
}
