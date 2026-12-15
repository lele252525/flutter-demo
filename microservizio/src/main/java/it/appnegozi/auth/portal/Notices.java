package it.appnegozi.auth.portal;

import java.util.Map;

/**
 * Messaggi di conferma mostrati dopo un'operazione.
 * Dopo ogni POST il portale reindirizza a una pagina GET con ?esito=codice
 * (schema Post/Redirect/Get: ricaricare la pagina non ripete l'operazione).
 */
final class Notices {

    private static final Map<String, String> TEXTS = Map.ofEntries(
            Map.entry("negozio-creato", "Negozio creato. Il database verrà preparato alla prima richiesta dell'app."),
            Map.entry("negozio-salvato", "Dati del negozio salvati."),
            Map.entry("negozio-sospeso", "Negozio sospeso: i clienti e lo staff non possono più accedere."),
            Map.entry("negozio-riattivato", "Negozio riattivato."),
            Map.entry("database-salvato", "Collegamento al database salvato."),
            Map.entry("staff-aggiunto", "Persona aggiunta allo staff."),
            Map.entry("staff-rimosso", "Persona rimossa dallo staff."),
            Map.entry("utente-creato", "Utente creato. Ora puoi aggiungerlo allo staff di un negozio."),
            Map.entry("utente-disattivato", "Utente disattivato: non può più accedere."),
            Map.entry("utente-riattivato", "Utente riattivato."),
            Map.entry("password-cambiata", "Password cambiata."));

    private Notices() {
    }

    static String text(String code) {
        return code == null ? null : TEXTS.get(code);
    }
}
