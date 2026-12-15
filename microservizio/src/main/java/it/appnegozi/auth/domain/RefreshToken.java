package it.appnegozi.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Gettone di rinnovo di un commerciante su un dispositivo: permette all'app
 * di riaprirsi da sola fino a {@link #expiresAt}. Si salva solo l'impronta.
 */
@Entity
@Table(name = "refresh_token")
public class RefreshToken {

    @Id
    public UUID id = UUID.randomUUID();

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    public AppUser user;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    public Tenant tenant;

    @Column(name = "token_hash")
    public String tokenHash;

    @Column(name = "expires_at")
    public OffsetDateTime expiresAt;

    @Column(name = "created_at")
    public OffsetDateTime createdAt = OffsetDateTime.now();
}
