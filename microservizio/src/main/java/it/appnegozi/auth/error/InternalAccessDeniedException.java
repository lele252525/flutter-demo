package it.appnegozi.auth.error;

/** Chiamata all'API interna senza la chiave corretta. */
public class InternalAccessDeniedException extends AppException {

    public InternalAccessDeniedException() {
        super("Chiave API interna mancante o non valida");
    }

    @Override
    public int status() {
        return 401;
    }

    @Override
    public String code() {
        return "INTERNAL_ACCESS_DENIED";
    }
}
