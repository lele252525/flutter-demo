package it.appnegozi.auth.security;

import jakarta.enterprise.context.ApplicationScoped;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** Genera i gettoni di rinnovo e ne calcola l'impronta da salvare. */
@ApplicationScoped
public class RefreshTokens {

    private final SecureRandom random = new SecureRandom();

    /** 32 byte casuali (256 bit) in Base64 URL-safe: impossibili da indovinare. */
    public String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Impronta SHA-256 in esadecimale: è questa che finisce nel database. */
    public String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
