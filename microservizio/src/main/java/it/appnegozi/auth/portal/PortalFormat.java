package it.appnegozi.auth.portal;

import io.quarkus.qute.TemplateExtension;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Funzioni di formattazione usabili nei template:
 * {evento.occurredAt.dataOra} → "15/12/2026 14:52".
 */
@TemplateExtension
public class PortalFormat {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final Map<String, String> ACTIONS = Map.ofEntries(
            Map.entry("NEGOZIO_CREATO", "Negozio creato"),
            Map.entry("NEGOZIO_MODIFICATO", "Negozio modificato"),
            Map.entry("NEGOZIO_SOSPESO", "Negozio sospeso"),
            Map.entry("NEGOZIO_RIATTIVATO", "Negozio riattivato"),
            Map.entry("DATABASE_MODIFICATO", "Database modificato"),
            Map.entry("STAFF_AGGIUNTO", "Staff aggiunto"),
            Map.entry("STAFF_RIMOSSO", "Staff rimosso"),
            Map.entry("UTENTE_CREATO", "Utente creato"),
            Map.entry("UTENTE_DISATTIVATO", "Utente disattivato"),
            Map.entry("UTENTE_RIATTIVATO", "Utente riattivato"),
            Map.entry("PASSWORD_CAMBIATA", "Password cambiata"));

    static String dataOra(OffsetDateTime time) {
        return time == null ? "—" : time.atZoneSameInstant(ROME).format(DATE_TIME);
    }

    static String data(OffsetDateTime time) {
        return time == null ? "—" : time.atZoneSameInstant(ROME).format(DATE);
    }

    /** "NEGOZIO_CREATO" → "Negozio creato". */
    static String azione(String code) {
        return ACTIONS.getOrDefault(code, code);
    }

    /**
     * Colore del testo leggibile sopra il colore del negozio:
     * {tenant.primaryColor.testoSopra} → bianco sui colori scuri, nero su quelli chiari.
     */
    static String testoSopra(String hex) {
        if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
            return "#ffffff";
        }
        double r = Integer.parseInt(hex.substring(1, 3), 16) / 255.0;
        double g = Integer.parseInt(hex.substring(3, 5), 16) / 255.0;
        double b = Integer.parseInt(hex.substring(5, 7), 16) / 255.0;
        double luminance = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
        return luminance > 0.36 ? "#14110f" : "#ffffff";
    }

    private static double lin(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** Il codice da dare ai clienti, in maiuscolo come lo stampa il negozio. */
    static String codiceCliente(String slug) {
        return slug == null ? "" : slug.toUpperCase();
    }
}
