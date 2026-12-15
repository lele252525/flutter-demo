package it.appnegozi.shop.tenancy;

import it.appnegozi.shop.web.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.UUID;

/**
 * Gira DOPO Spring Security, quando il token è già stato verificato.
 * Legge il negozio dal token, prepara il suo database e lo mette nel
 * {@link TenantContext} per tutta la durata della richiesta.
 */
@Component
public class TenantContextFilter extends OncePerRequestFilter {

    public static final String CLAIM_TENANT_ID = "tenant_id";
    public static final String CLAIM_TENANT_SLUG = "tenant_slug";

    private final TenantDataSources dataSources;
    private final JsonMapper jsonMapper;

    public TenantContextFilter(TenantDataSources dataSources, JsonMapper jsonMapper) {
        this.dataSources = dataSources;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth)) {
            chain.doFilter(request, response); // richiesta pubblica (es. /actuator/health)
            return;
        }

        UUID tenantId = UUID.fromString(auth.getToken().getClaimAsString(CLAIM_TENANT_ID));
        try {
            dataSources.dataSourceFor(tenantId); // la prima volta crea la pool e aggiorna lo schema
        } catch (TenantUnavailableException e) {
            writeError(response, HttpStatus.FORBIDDEN, "TENANT_UNAVAILABLE", "Il negozio non è disponibile");
            return;
        } catch (DirectoryUnavailableException e) {
            logger.error("Microservizio non raggiungibile", e);
            writeError(response, HttpStatus.SERVICE_UNAVAILABLE, "DIRECTORY_UNAVAILABLE",
                    "Servizio temporaneamente non disponibile");
            return;
        }

        TenantContext.set(new CurrentTenant(tenantId, auth.getToken().getClaimAsString(CLAIM_TENANT_SLUG)));
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear(); // il thread torna nel pool di Tomcat: va sempre ripulito
        }
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), new ErrorResponse(code, message));
    }
}
