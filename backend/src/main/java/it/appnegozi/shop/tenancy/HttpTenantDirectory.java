package it.appnegozi.shop.tenancy;

import it.appnegozi.shop.config.AppProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/** Chiede al microservizio (API interna) dove si trova il database del negozio. */
@Component
public class HttpTenantDirectory implements TenantDirectory {

    private final RestClient client;

    public HttpTenantDirectory(RestClient.Builder builder, AppProperties properties) {
        this.client = builder
                .baseUrl(properties.directory().baseUrl())
                .defaultHeader("X-Internal-Api-Key", properties.directory().internalApiKey())
                .build();
    }

    @Override
    public TenantDatasource datasourceOf(UUID tenantId) {
        try {
            return client.get()
                    .uri("/internal/tenants/{id}/datasource", tenantId)
                    .retrieve()
                    .body(TenantDatasource.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new TenantUnavailableException(tenantId);
            }
            throw new DirectoryUnavailableException(e); // es. 401: chiave interna sbagliata
        } catch (ResourceAccessException e) {
            throw new DirectoryUnavailableException(e);
        }
    }
}
