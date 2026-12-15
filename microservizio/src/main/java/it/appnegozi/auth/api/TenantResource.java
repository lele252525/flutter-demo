package it.appnegozi.auth.api;

import it.appnegozi.auth.api.dto.TenantInfo;
import it.appnegozi.auth.service.TenantService;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** Endpoint pubblici sui negozi (≈ un @RestController di Spring). */
@Path("/api/tenants")
@Produces(MediaType.APPLICATION_JSON)
public class TenantResource {

    private final TenantService tenantService;

    public TenantResource(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    /** Dato il codice, restituisce nome, colore, moduli e indirizzo del backend del negozio. */
    @GET
    @Path("/{slug}")
    @Transactional
    public TenantInfo resolve(@PathParam("slug") String slug) {
        return TenantInfo.from(tenantService.findActiveBySlug(slug));
    }
}
