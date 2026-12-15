package it.appnegozi.auth.domain;

/** Ruolo di un utente in un negozio. */
public enum Role {
    /** Titolare. */
    OWNER,
    /** Commesso. */
    STAFF,
    /** Cliente (ospite): non è salvato nel catalogo, esiste solo nel token. */
    CUSTOMER
}
