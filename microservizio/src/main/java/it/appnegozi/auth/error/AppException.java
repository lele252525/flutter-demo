package it.appnegozi.auth.error;

/** Errore applicativo con stato HTTP e codice leggibile dall'app. */
public abstract class AppException extends RuntimeException {

    protected AppException(String message) {
        super(message);
    }

    public abstract int status();

    public abstract String code();
}
