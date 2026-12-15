package it.appnegozi.auth.error;

/**
 * Credenziali non valide. Il messaggio è volutamente generico: non deve far
 * capire se l'email esiste oppure no.
 */
public class InvalidCredentialsException extends AppException {

    public InvalidCredentialsException() {
        super("Email o password non valide");
    }

    @Override
    public int status() {
        return 401;
    }

    @Override
    public String code() {
        return "INVALID_CREDENTIALS";
    }
}
