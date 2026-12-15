package it.appnegozi.auth.api;

import it.appnegozi.auth.api.dto.DatasourceInfo;
import it.appnegozi.auth.config.AppConfig;
import it.appnegozi.auth.error.InternalAccessDeniedException;
import it.appnegozi.auth.service.TenantService;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/**
 * API INTERNA: usata solo dal backend dei negozi, mai dall'app.
 * In produzione questo percorso non va esposto su Internet (rete privata),
 * e in più è protetto dalla chiave X-Internal-Api-Key.
 */
@Path("/internal/tenants")
@Produces(MediaType.APPLICATION_JSON)
public class InternalResource {

    private final TenantService tenantService;
    private final byte[] expectedKey;

    public InternalResource(TenantService tenantService, AppConfig config) {
        this.tenantService = tenantService;
        this.expectedKey = config.internal().apiKey().getBytes(StandardCharsets.UTF_8);
    }

    @GET
    @Path("/{tenantId}/datasource")
    @Transactional
    @Operation(hidden = true)
    public DatasourceInfo datasource(@PathParam("tenantId") UUID tenantId,
                                     @HeaderParam("X-Internal-Api-Key") String apiKey) {
        // Confronto a tempo costante: non rivela quanti caratteri sono giusti
        if (apiKey == null || !MessageDigest.isEqual(expectedKey, apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new InternalAccessDeniedException();
        }
        return tenantService.datasourceOf(tenantId);
    }
}
