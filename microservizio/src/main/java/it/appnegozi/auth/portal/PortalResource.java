package it.appnegozi.auth.portal;

import io.quarkus.qute.CheckedTemplate;
import io.quarkus.qute.TemplateInstance;
import it.appnegozi.auth.domain.AuditEvent;
import it.appnegozi.auth.domain.Tenant;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.jboss.resteasy.reactive.RestQuery;

import java.net.URI;
import java.util.List;

/**
 * Portale: accesso, cruscotto e registro attività.
 * È un controller MVC: il metodo prepara i dati (modello) e li passa a un
 * template Qute (vista) in src/main/resources/templates/PortalResource/.
 * Chi può entrare lo decide la configurazione in application.properties
 * (quarkus.http.auth.permission.portale.*): solo il ruolo "admin".
 */
@Path("/portale")
@Produces(MediaType.TEXT_HTML)
public class PortalResource {

    /** Ogni metodo corrisponde a un file .html con lo stesso nome; Quarkus controlla i tipi alla compilazione. */
    @CheckedTemplate
    static class Templates {
        static native TemplateInstance login(boolean error, boolean loggedOut);

        static native TemplateInstance dashboard(DashboardStats stats, List<Tenant> latestTenants,
                                                 List<AuditEvent> latestEvents);

        static native TemplateInstance activity(List<AuditEvent> events);
    }

    private final PortalTenantService tenants;
    private final AuditService audit;

    public PortalResource(PortalTenantService tenants, AuditService audit) {
        this.tenants = tenants;
        this.audit = audit;
    }

    @GET
    @Path("/login")
    @Operation(hidden = true)
    public TemplateInstance login(@RestQuery String errore, @RestQuery String uscito) {
        return Templates.login(errore != null, uscito != null);
    }

    @GET
    @Operation(hidden = true)
    public TemplateInstance dashboard() {
        return Templates.dashboard(tenants.stats(), tenants.latest(5), audit.latest(8));
    }

    @GET
    @Path("/attivita")
    @Operation(hidden = true)
    public TemplateInstance activity() {
        return Templates.activity(audit.latest(200));
    }

    /** Uscita: cancella il cookie di sessione del portale. */
    @POST
    @Path("/esci")
    @Operation(hidden = true)
    public Response logout() {
        NewCookie expired = new NewCookie.Builder("quarkus-credential").path("/").maxAge(0).httpOnly(true).build();
        return Response.seeOther(URI.create("/portale/login?uscito=1")).cookie(expired).build();
    }
}
