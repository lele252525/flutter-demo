package it.appnegozi.auth.security;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@QuarkusTest
class SecretCipherTest {

    @Inject
    SecretCipher cipher;

    @Test
    void cifraEDecifra() {
        String encrypted = cipher.encrypt("segreto");
        assertEquals("segreto", cipher.decrypt(encrypted));
    }

    @Test
    void stessoTestoDaRisultatiDiversi() {
        // IV casuale: due cifrature dello stesso testo non si somigliano
        assertNotEquals(cipher.encrypt("segreto"), cipher.encrypt("segreto"));
    }

    @Test
    void datoAlteratoVieneRifiutato() {
        byte[] bytes = java.util.Base64.getDecoder().decode(cipher.encrypt("segreto"));
        bytes[bytes.length / 2] ^= 1; // cambio un solo bit
        String tampered = java.util.Base64.getEncoder().encodeToString(bytes);
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(tampered));
    }
}
