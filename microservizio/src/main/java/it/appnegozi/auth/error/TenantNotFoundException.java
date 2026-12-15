package it.appnegozi.auth.error;

public class TenantNotFoundException extends AppException {

    public TenantNotFoundException(String reference) {
        super("Nessun negozio attivo con codice " + reference);
    }

    @Override
    public int status() {
        return 404;
    }

    @Override
    public String code() {
        return "TENANT_NOT_FOUND";
    }
}
