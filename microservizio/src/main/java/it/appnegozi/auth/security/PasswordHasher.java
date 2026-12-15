package it.appnegozi.auth.security;

import io.quarkus.elytron.security.common.BcryptUtil;
import jakarta.enterprise.context.ApplicationScoped;

/** Hash e verifica delle password con bcrypt (≈ BCryptPasswordEncoder di Spring Security). */
@ApplicationScoped
public class PasswordHasher {

    /**
     * Hash di una password a caso, usato quando l'email non esiste: così il
     * login impiega lo stesso tempo e non rivela quali email sono registrate.
     */
    private final String dummyHash = BcryptUtil.bcryptHash("password-che-non-esiste");

    public String hash(String plainPassword) {
        return BcryptUtil.bcryptHash(plainPassword);
    }

    public boolean matches(String plainPassword, String hash) {
        return BcryptUtil.matches(plainPassword, hash);
    }

    /** Spreca lo stesso tempo di una verifica vera. */
    public void simulateCheck(String plainPassword) {
        BcryptUtil.matches(plainPassword, dummyHash);
    }
}
