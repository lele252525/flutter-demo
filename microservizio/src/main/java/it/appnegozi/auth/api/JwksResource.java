package it.appnegozi.auth.api;

import it.appnegozi.auth.security.JwtKeys;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;

/**
 * Chiave pubblica per verificare i token. In Spring Boot basterà:
 * spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://.../.well-known/jwks.json
 */
@Path("/.well-known/jwks.json")
public class JwksResource {

    private final JwtKeys keys;

    public JwksResource(JwtKeys keys) {
        this.keys = keys;
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Map<String, Object> jwks() {
        return Map.of("keys", List.of(keys.publicJwk()));
    }
}
