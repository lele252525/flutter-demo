package it.appnegozi.auth.portal;

import io.quarkus.qute.CheckedTemplate;
import io.quarkus.qute.TemplateInstance;
import it.appnegozi.auth.domain.AppUser;
import it.appnegozi.auth.domain.Membership;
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

/** Pagine "Utenti" del portale: titolari e commessi. */
@Path("/portale/utenti")
@Produces(MediaType.TEXT_HTML)
public class PortalUserResource {

    @CheckedTemplate
    static class Templates {
        static native TemplateInstance list(List<AppUser> users, String query, String notice);

        static native TemplateInstance create(String email, String displayName, Map<String, String> errors,
                                              int minPasswordLength);

        static native TemplateInstance detail(AppUser user, List<Membership> memberships,
                                              Map<String, String> errors, String notice, int minPasswordLength);
    }

    private static final int UNPROCESSABLE = 422;

    private final PortalUserService service;

    public PortalUserResource(PortalUserService service) {
        this.service = service;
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
        return Templates.create("", "", Map.of(), PortalUserService.MIN_PASSWORD_LENGTH);
    }

    @POST
    @Path("/nuovo")
    @Operation(hidden = true)
    public Response create(@RestForm String email, @RestForm String displayName, @RestForm String password) {
        try {
            AppUser user = service.create(email, displayName, password);
            return redirect("/portale/utenti/" + user.id + "?esito=utente-creato");
        } catch (PortalValidationException e) {
            return Response.status(UNPROCESSABLE)
                    .entity(Templates.create(email, displayName, e.errors(), PortalUserService.MIN_PASSWORD_LENGTH))
                    .build();
        }
    }

    @GET
    @Path("/{id}")
    @Operation(hidden = true)
    public TemplateInstance detail(@RestPath UUID id, @RestQuery String esito) {
        return page(id, Map.of(), Notices.text(esito));
    }

    @POST
    @Path("/{id}/stato")
    @Operation(hidden = true)
    public Response status(@RestPath UUID id, @RestForm String enabled) {
        boolean enable = "true".equals(enabled);
        service.setEnabled(id, enable);
        return redirect("/portale/utenti/" + id + "?esito=" + (enable ? "utente-riattivato" : "utente-disattivato"));
    }

    @POST
    @Path("/{id}/password")
    @Operation(hidden = true)
    public Response password(@RestPath UUID id, @RestForm String password) {
        try {
            service.resetPassword(id, password);
            return redirect("/portale/utenti/" + id + "?esito=password-cambiata");
        } catch (PortalValidationException e) {
            return Response.status(UNPROCESSABLE).entity(page(id, e.errors(), null)).build();
        }
    }

    private TemplateInstance page(UUID id, Map<String, String> errors, String notice) {
        return Templates.detail(service.get(id), service.membershipsOf(id), errors, notice,
                PortalUserService.MIN_PASSWORD_LENGTH);
    }

    private static Response redirect(String location) {
        return Response.seeOther(URI.create(location)).build();
    }
}
