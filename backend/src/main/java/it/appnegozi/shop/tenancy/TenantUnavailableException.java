package it.appnegozi.shop.tenancy;

import java.util.UUID;

/** Il negozio del token non esiste più o è sospeso. */
public class TenantUnavailableException extends RuntimeException {

    public TenantUnavailableException(UUID tenantId) {
        super("Negozio non disponibile: " + tenantId);
    }
}
