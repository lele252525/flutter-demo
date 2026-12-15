package it.appnegozi.auth.portal;

import io.quarkus.qute.CheckedTemplate;
import io.quarkus.qute.TemplateInstance;
import it.appnegozi.auth.config.AppConfig;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.domain.Role;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.domain.TenantStatus;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Pagine "Negozi" del portale. */
@Path("/portale/negozi")
@Produces(MediaType.TEXT_HTML)
public class PortalTenantResource {

    @CheckedTemplate
    static class Templates {
        static native TemplateInstance list(List<Tenant> tenants, String query, String notice);

        static native TemplateInstance create(TenantForm form, boolean createDatabase, DatasourceForm datasource,
                                              boolean provisioningEnabled, Map<String, String> errors);

        static native TemplateInstance detail(Tenant tenant, TenantForm form, DatasourceForm datasource,
                                              List<Membership> staff, Map<String, String> errors, String notice,
                                              PortalTenantService.ConnectionCheck check);
    }

    private static final int UNPROCESSABLE = 422;

    private final PortalTenantService service;
    private final ProvisioningService provisioning;
    private final AppConfig config;

    public PortalTenantResource(PortalTenantService service, ProvisioningService provisioning, AppConfig config) {
        this.service = service;
        this.provisioning = provisioning;
        this.config = config;
    }

    @GET
    @Operation(hidden = true)
    public TemplateInstance list(@RestQuery("q") String query, @RestQuery String esito) {
        return Templates.list(service.search(query), query == null ? "" : query, Notices.text(esito));
    }

    @GET
    @Path("/nuovo")
    @Operation(hidden = true)
    public TemplateInstance newForm() {
        return Templates.create(TenantForm.empty(config.portal().defaultApiBaseUrl().orElse("https://")),
                provisioning.isEnabled(), DatasourceForm.empty(), provisioning.isEnabled(), Map.of());
    }

    @POST
    @Path("/nuovo")
    @Operation(hidden = true)
    public Response create(@RestForm String slug, @RestForm String name, @RestForm String primaryColor,
                           @RestForm String catalog, @RestForm String promotions, @RestForm String apiBaseUrl,
                           @RestForm String databaseMode, @RestForm String jdbcUrl, @RestForm String dbUsername,
                           @RestForm String dbPassword) {
        TenantForm form = new TenantForm(slug, name, primaryColor, catalog != null, promotions != null, apiBaseUrl);
        boolean createDatabase = !"esistente".equals(databaseMode);
        DatasourceForm datasource = new DatasourceForm(jdbcUrl, dbUsername, dbPassword);
        try {
            Tenant tenant = service.create(form, createDatabase, datasource);
            return redirect("/portale/negozi/" + tenant.id + "?esito=negozio-creato");
        } catch (PortalValidationException e) {
            // la password non viene rimandata al browser
            DatasourceForm safe = new DatasourceForm(jdbcUrl, dbUsername, "");
            return Response.status(UNPROCESSABLE)
                    .entity(Templates.create(form, createDatabase, safe, provisioning.isEnabled(), e.errors()))
                    .build();
        }
    }

    @GET
    @Path("/{id}")
    @Operation(hidden = true)
    public TemplateInstance detail(@RestPath UUID id, @RestQuery String esito) {
        return page(id, null, Map.of(), Notices.text(esito), null);
    }

    @POST
    @Path("/{id}")
    @Operation(hidden = true)
    public Response update(@RestPath UUID id, @RestForm String name, @RestForm String primaryColor,
                           @RestForm String catalog, @RestForm String promotions, @RestForm String apiBaseUrl) {
        TenantForm form = new TenantForm(null, name, primaryColor, catalog != null, promotions != null, apiBaseUrl);
        try {
            service.update(id, form);
            return redirect("/portale/negozi/" + id + "?esito=negozio-salvato");
        } catch (PortalValidationException e) {
            return Response.status(UNPROCESSABLE).entity(page(id, form, e.errors(), null, null)).build();
        }
    }

    @POST
    @Path("/{id}/stato")
    @Operation(hidden = true)
    public Response status(@RestPath UUID id, @RestForm String status) {
        TenantStatus newStatus = "SUSPENDED".equals(status) ? TenantStatus.SUSPENDED : TenantStatus.ACTIVE;
        service.setStatus(id, newStatus);
        return redirect("/portale/negozi/" + id + "?esito="
                + (newStatus == TenantStatus.SUSPENDED ? "negozio-sospeso" : "negozio-riattivato"));
    }

    @POST
    @Path("/{id}/database")
    @Operation(hidden = true)
    public Response database(@RestPath UUID id, @RestForm String jdbcUrl, @RestForm String dbUsername,
                             @RestForm String dbPassword) {
        try {
            service.updateDatasource(id, new DatasourceForm(jdbcUrl, dbUsername, dbPassword));
            return redirect("/portale/negozi/" + id + "?esito=database-salvato");
        } catch (PortalValidationException e) {
            return Response.status(UNPROCESSABLE).entity(page(id, null, e.errors(), null, null)).build();
        }
    }

    @POST
    @Path("/{id}/database/verifica")
    @Operation(hidden = true)
    public TemplateInstance checkDatabase(@RestPath UUID id) {
        return page(id, null, Map.of(), null, service.checkConnection(id));
    }

    @POST
    @Path("/{id}/staff")
    @Operation(hidden = true)
    public Response addStaff(@RestPath UUID id, @RestForm String staffEmail, @RestForm String staffRole) {
        try {
            service.addStaff(id, staffEmail, "OWNER".equals(staffRole) ? Role.OWNER : Role.STAFF);
            return redirect("/portale/negozi/" + id + "?esito=staff-aggiunto#staff");
        } catch (PortalValidationException e) {
            return Response.status(UNPROCESSABLE).entity(page(id, null, e.errors(), null, null)).build();
        }
    }

    @POST
    @Path("/{id}/staff/{membershipId}/rimuovi")
    @Operation(hidden = true)
    public Response removeStaff(@RestPath UUID id, @RestPath UUID membershipId) {
        service.removeStaff(id, membershipId);
        return redirect("/portale/negozi/" + id + "?esito=staff-rimosso#staff");
    }

    private TemplateInstance page(UUID id, TenantForm form, Map<String, String> errors, String notice,
                                  PortalTenantService.ConnectionCheck check) {
        Tenant tenant = service.get(id);
        DatasourceForm datasource = service.datasourceOf(id)
                .map(ds -> new DatasourceForm(ds.jdbcUrl, ds.dbUsername, "")) // la password non si mostra mai
                .orElse(DatasourceForm.empty());
        return Templates.detail(tenant, form != null ? form : TenantForm.of(tenant), datasource,
                service.staffOf(id), errors, notice, check);
    }

    private static Response redirect(String location) {
        return Response.seeOther(URI.create(location)).build();
    }
}
