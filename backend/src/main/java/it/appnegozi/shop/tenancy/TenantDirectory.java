package it.appnegozi.shop.tenancy;

import java.util.UUID;

/**
 * Sa dove si trova il database di ogni negozio.
 * Implementazione reale: {@link HttpTenantDirectory} (chiede al microservizio).
 * Nei test viene sostituita da un mock.
 */
public interface TenantDirectory {

    /**
     * @throws TenantUnavailableException se il negozio non esiste o è sospeso
     * @throws DirectoryUnavailableException se il microservizio non risponde
     */
    TenantDatasource datasourceOf(UUID tenantId);
}
