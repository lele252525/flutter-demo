package it.appnegozi.auth.security;

import io.quarkus.logging.Log;
import io.smallrye.jwt.util.KeyUtils;
import it.appnegozi.auth.config.AppConfig;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/**
 * Chiavi RSA per firmare i token.
 * <ul>
 *   <li>La chiave PRIVATA resta solo qui: serve a firmare.</li>
 *   <li>La chiave PUBBLICA è pubblicata su /.well-known/jwks.json: il backend
 *       Spring Boot la usa per verificare i token senza chiamare questo servizio.</li>
 * </ul>
 */
@ApplicationScoped
public class JwtKeys {

    private final PrivateKey privateKey;
    private final RSAPublicKey publicKey;
    private final String keyId;

    public JwtKeys(AppConfig config) throws Exception {
        var jwt = config.jwt();
        if (jwt.privateKeyLocation().isPresent() && jwt.publicKeyLocation().isPresent()) {
            privateKey = KeyUtils.readPrivateKey(jwt.privateKeyLocation().get());
            publicKey = (RSAPublicKey) KeyUtils.readPublicKey(jwt.publicKeyLocation().get());
        } else {
            // Solo sviluppo e test: in produzione le proprietà sono obbligatorie
            Log.warn("Chiavi JWT non configurate: genero una coppia temporanea (solo sviluppo)");
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            privateKey = pair.getPrivate();
            publicKey = (RSAPublicKey) pair.getPublic();
        }
        keyId = thumbprint(publicKey);
    }

    public PrivateKey privateKey() {
        return privateKey;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    public String keyId() {
        return keyId;
    }

    /** La chiave pubblica nel formato JWK (standard RFC 7517). */
    public Map<String, Object> publicJwk() {
        return Map.of(
                "kty", "RSA",
                "use", "sig",
                "alg", "RS256",
                "kid", keyId,
                "n", base64Url(publicKey.getModulus()),
                "e", base64Url(publicKey.getPublicExponent()));
    }

    private static String thumbprint(RSAPublicKey key) throws NoSuchAlgorithmException {
        // Impronta RFC 7638: SHA-256 dei campi obbligatori in ordine alfabetico
        String json = "{\"e\":\"" + base64Url(key.getPublicExponent())
                + "\",\"kty\":\"RSA\",\"n\":\"" + base64Url(key.getModulus()) + "\"}";
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static String base64Url(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length); // toglie il byte di segno
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
