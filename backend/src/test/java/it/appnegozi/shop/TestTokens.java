package it.appnegozi.shop;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Crea token come quelli del microservizio, firmati con una chiave di test.
 * Così i test del backend non hanno bisogno del microservizio acceso.
 */
public final class TestTokens {

    public static final String ISSUER = "https://auth.appnegozi.local";
    public static final String AUDIENCE = "app-negozi";

    private static final KeyPair KEYS = newKeyPair();
    private static final KeyPair OTHER_KEYS = newKeyPair();

    private TestTokens() {
    }

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) KEYS.getPublic();
    }

    public static String token(UUID tenantId, String slug, String role) {
        return sign(KEYS, claims(tenantId, slug, role, AUDIENCE, Instant.now().plusSeconds(3600)));
    }

    public static String tokenForOtherAudience(UUID tenantId, String slug, String role) {
        return sign(KEYS, claims(tenantId, slug, role, "altra-app", Instant.now().plusSeconds(3600)));
    }

    public static String expiredToken(UUID tenantId, String slug, String role) {
        return sign(KEYS, claims(tenantId, slug, role, AUDIENCE, Instant.now().minusSeconds(3600)));
    }

    /** Firmato con una chiave diversa: come un token falsificato. */
    public static String forgedToken(UUID tenantId, String slug, String role) {
        return sign(OTHER_KEYS, claims(tenantId, slug, role, AUDIENCE, Instant.now().plusSeconds(3600)));
    }

    private static JWTClaimsSet claims(UUID tenantId, String slug, String role, String audience, Instant expiry) {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(audience)
                .subject(role.equals("CUSTOMER") ? "guest:" + UUID.randomUUID() : UUID.randomUUID().toString())
                .claim("tenant_id", tenantId.toString())
                .claim("tenant_slug", slug)
                .claim("role", role)
                .claim("groups", List.of(role))
                .issueTime(Date.from(expiry.minusSeconds(7200)))
                .expirationTime(Date.from(expiry))
                .build();
    }

    private static String sign(KeyPair keys, JWTClaimsSet claims) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims);
            jwt.sign(new RSASSASigner(keys.getPrivate()));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static KeyPair newKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
