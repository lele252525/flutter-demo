package it.appnegozi.shop.config;

import it.appnegozi.shop.tenancy.TenantContextFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.UUID;

/**
 * Sicurezza: ogni chiamata a /api/** deve avere un token valido del microservizio.
 * Le rotte /api/manage/** sono solo per titolari e commessi.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity // @PreAuthorize sui metodi: alcune operazioni del gestionale sono solo del titolare
public class SecurityConfig {

    public static final String OWNER = "OWNER";
    public static final String STAFF = "STAFF";
    public static final String CUSTOMER = "CUSTOMER";

    /**
     * CORS: quali siti nel browser possono chiamare le API. Serve solo per provare
     * l'app Flutter compilata per il web (in sviluppo); l'app sul telefono non
     * ne ha bisogno. Vuoto (produzione) = nessun sito esterno.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origin-patterns:}") List<String> patterns) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> allowed = patterns.stream().map(String::strip).filter(p -> !p.isEmpty()).toList();
        if (!allowed.isEmpty()) {
            CorsConfiguration config = new CorsConfiguration();
            config.setAllowedOriginPatterns(allowed);
            config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
            config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
            config.setMaxAge(3600L);
            source.registerCorsConfiguration("/api/**", config);
        }
        return source;
    }

    @Bean
    @Order(2) // dopo quella del gestionale web (/gestionale/**, WebSecurityConfig)
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())                       // API senza cookie: CSRF non serve
                .cors(cors -> {})                                   // regole dal bean corsConfigurationSource
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        // la pagina d'errore di Spring Boot: senza, ogni errore 500 diventerebbe un 401 vuoto
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/manage/**").hasAnyRole(OWNER, STAFF)
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt.jwtAuthenticationConverter(rolesFromToken())))
                .httpBasic(b -> b.disable());
        return http.build();
    }

    /** Scarica la chiave pubblica dal microservizio (JWKS) e controlla emittente, destinatario e negozio. */
    @Bean
    JwtDecoder jwtDecoder(AppProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwt().jwkSetUri()).build();
        decoder.setJwtValidator(tokenValidator(properties.jwt()));
        return decoder;
    }

    /** Regole di validità del token: usate anche dai test. */
    public static OAuth2TokenValidator<Jwt> tokenValidator(AppProperties.Jwt settings) {
        OAuth2TokenValidator<Jwt> audience = token -> token.getAudience().contains(settings.audience())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Destinatario errato", null));
        OAuth2TokenValidator<Jwt> tenant = token -> isUuid(token.getClaimAsString(TenantContextFilter.CLAIM_TENANT_ID))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Negozio mancante", null));
        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(settings.issuer()), // firma, scadenza, emittente
                audience,
                tenant);
    }

    /** Il claim "groups" del token (es. ["OWNER"]) diventa il ruolo Spring ROLE_OWNER. */
    private static JwtAuthenticationConverter rolesFromToken() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("groups");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    private static boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
