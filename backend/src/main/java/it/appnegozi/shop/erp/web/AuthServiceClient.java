package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.config.AppProperties;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Il login del gestionale web passa dal microservizio, come quello dell'app:
 * le password stanno solo lì.
 */
@Component
public class AuthServiceClient {

    /** Esito del login: un token, oppure la lista dei negozi tra cui scegliere. */
    public record LoginResult(String accessToken, String refreshToken, String tenantName, List<Shop> shops, String error) {
    }

    public record Shop(String slug, String name) {
    }

    private final RestClient client;

    public AuthServiceClient(RestClient.Builder builder, AppProperties properties) {
        this.client = builder.baseUrl(properties.directory().baseUrl()).build();
    }

    @SuppressWarnings("unchecked")
    public LoginResult login(String email, String password, String tenantSlug) {
        Map<String, Object> body = new HashMap<>();
        body.put("email", email);
        body.put("password", password);
        if (tenantSlug != null && !tenantSlug.isBlank()) {
            body.put("tenant_slug", tenantSlug);
        }
        try {
            Map<String, Object> response = client.post().uri("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    })
                    .body(Map.class);
            if (response == null) {
                return new LoginResult(null, null, null, null, "Il servizio di accesso non ha risposto");
            }
            if (Boolean.TRUE.equals(response.get("tenant_selection_required"))) {
                List<Shop> shops = ((List<Map<String, Object>>) response.get("tenants")).stream()
                        .map(t -> new Shop((String) t.get("slug"), (String) t.get("name")))
                        .toList();
                return new LoginResult(null, null, null, shops, null);
            }
            if (response.get("access_token") instanceof String token) {
                String tenantName = response.get("tenant") instanceof Map<?, ?> tenant && tenant.get("name") instanceof String n
                        ? n : null;
                return new LoginResult(token, (String) response.get("refresh_token"), tenantName, null, null);
            }
            Object message = response.get("message");
            return new LoginResult(null, null, null, null, message != null ? message.toString() : "Email o password errate");
        } catch (RestClientException e) {
            return new LoginResult(null, null, null, null, "Il servizio di accesso non è raggiungibile. Riprova tra poco.");
        }
    }

    /** Il web non usa l'accesso automatico di 30 giorni: il gettone si annulla subito. */
    public void revoke(String refreshToken) {
        if (refreshToken == null) {
            return;
        }
        try {
            client.post().uri("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("refresh_token", refreshToken)).retrieve().toBodilessEntity();
        } catch (RestClientException ignored) {
            // scade comunque da solo
        }
    }
}
