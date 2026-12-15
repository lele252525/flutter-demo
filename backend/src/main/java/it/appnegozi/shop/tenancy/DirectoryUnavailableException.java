package it.appnegozi.shop.tenancy;

/** Il microservizio di autenticazione non risponde. */
public class DirectoryUnavailableException extends RuntimeException {

    public DirectoryUnavailableException(Throwable cause) {
        super("Microservizio di autenticazione non raggiungibile", cause);
    }
}
