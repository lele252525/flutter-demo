package it.appnegozi.auth.config;

import io.smallrye.config.ConfigMapping;

import java.time.Duration;
import java.util.Optional;

/**
 * Configurazione dell'applicazione (proprietà "app.*" in application.properties).
 * Equivale a una classe @ConfigurationProperties di Spring.
 */
@ConfigMapping(prefix = "app")
public interface AppConfig {

    Jwt jwt();

    Crypto crypto();

    Internal internal();

    Dev dev();

    interface Jwt {
        String issuer();

        String audience();

        Duration merchantTokenTtl();

        Duration guestTokenTtl();

        /** File PEM della chiave privata (obbligatorio in produzione). */
        Optional<String> privateKeyLocation();

        /** File PEM della chiave pubblica (obbligatorio in produzione). */
        Optional<String> publicKeyLocation();
    }

    interface Crypto {
        /** Chiave AES-256 in Base64 per cifrare le password dei database dei negozi. */
        String datasourceKey();
    }

    interface Internal {
        /** Chiave che il backend dei negozi deve inviare nell'header X-Internal-Api-Key. */
        String apiKey();
    }

    interface Dev {
        /** Backend dei negozi demo (visto dall'emulatore Android). */
        String tenantApiBaseUrl();

        /** Host:porta del Postgres con i database dei negozi demo. */
        String tenantDbHost();
    }
}
