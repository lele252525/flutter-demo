package it.appnegozi.auth.security;

import io.smallrye.jwt.build.Jwt;
import it.appnegozi.auth.config.AppConfig;
import it.appnegozi.auth.domain.Role;
import it.appnegozi.auth.domain.Tenant;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;
import java.util.Set;

/**
 * Crea i token JWT firmati (RS256).
 * Il token dice al backend: chi sei (sub), in quale negozio (tenant_id) e con quale ruolo.
 */
@ApplicationScoped
public class TokenService {

    public static final String CLAIM_TENANT_ID = "tenant_id";
    public static final String CLAIM_TENANT_SLUG = "tenant_slug";
    public static final String CLAIM_ROLE = "role";

    private final AppConfig config;
    private final JwtKeys keys;

    public TokenService(AppConfig config, JwtKeys keys) {
        this.config = config;
        this.keys = keys;
    }

    public IssuedToken issue(String subject, Tenant tenant, Role role) {
        Duration ttl = role == Role.CUSTOMER
                ? config.jwt().guestTokenTtl()
                : config.jwt().merchantTokenTtl();

        String token = Jwt.issuer(config.jwt().issuer())
                .audience(config.jwt().audience())
                .subject(subject)
                .claim(CLAIM_TENANT_ID, tenant.id.toString())
                .claim(CLAIM_TENANT_SLUG, tenant.slug)
                .claim(CLAIM_ROLE, role.name())
                .groups(Set.of(role.name()))
                .expiresIn(ttl)
                .jws()
                .keyId(keys.keyId())
                .sign(keys.privateKey());

        return new IssuedToken(token, ttl.toSeconds());
    }

    public record IssuedToken(String value, long expiresInSeconds) {
    }
}
