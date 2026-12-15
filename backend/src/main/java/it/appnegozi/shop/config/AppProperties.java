package it.appnegozi.shop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configurazione "app.*" di application.properties. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Directory directory, Tenancy tenancy) {

    /** Token emessi dal microservizio. */
    public record Jwt(String issuer, String audience, String jwkSetUri) {
    }

    /** API interna del microservizio che dice dove sta il database di un negozio. */
    public record Directory(String baseUrl, String internalApiKey) {
    }

    /**
     * @param maxPoolSize connessioni massime per OGNI negozio
     * @param demoData    se true applica anche database/demo/&lt;slug&gt; (solo sviluppo e test)
     */
    public record Tenancy(int maxPoolSize, boolean demoData) {
    }
}
