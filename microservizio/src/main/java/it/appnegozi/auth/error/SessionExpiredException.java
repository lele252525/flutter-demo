package it.appnegozi.auth.error;

/**
 * Il gettone di rinnovo non vale più: scaduto (30 giorni), revocato dal
 * portale, utente disattivato o non più nello staff, negozio sospeso.
 * L'app deve chiedere di nuovo email e password.
 */
public class SessionExpiredException extends AppException {

    public SessionExpiredException() {
        super("Accesso scaduto: inserisci di nuovo email e password");
    }

    @Override
    public int status() {
        return 401;
    }

    @Override
    public String code() {
        return "SESSION_EXPIRED";
    }
}
