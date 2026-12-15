package it.appnegozi.auth.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import it.appnegozi.auth.domain.RefreshToken;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class RefreshTokenRepository implements PanacheRepositoryBase<RefreshToken, UUID> {

    public Optional<RefreshToken> findByHash(String tokenHash) {
        return find("tokenHash", tokenHash).firstResultOptional();
    }

    /** Disconnette l'utente da tutti i dispositivi (es. password cambiata). */
    public long deleteByUser(UUID userId) {
        return delete("user.id", userId);
    }

    /** Disconnette l'utente da un negozio (es. tolto dallo staff). */
    public long deleteByUserAndTenant(UUID userId, UUID tenantId) {
        return delete("user.id = ?1 and tenant.id = ?2", userId, tenantId);
    }

    /** Pulizia dei gettoni scaduti di un utente. */
    public long deleteExpired(UUID userId) {
        return delete("user.id = ?1 and expiresAt < ?2", userId, OffsetDateTime.now());
    }
}
