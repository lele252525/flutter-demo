package it.appnegozi.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Un negozio (tenant) e la sua configurazione pubblica.
 * Con Panache i campi possono essere pubblici: Quarkus genera getter e setter.
 */
@Entity
@Table(name = "tenant")
public class Tenant {

    @Id
    public UUID id;

    /** Codice che il cliente inserisce nell'app (minuscolo, es. "otticarossi"). */
    public String slug;

    public String name;

    @Column(name = "primary_color")
    public String primaryColor;

    /** Moduli attivi, es. {"catalog", "promotions"}. Colonna Postgres text[]. */
    @Column(name = "modules")
    public String[] modules;

    /** Backend che serve questo negozio: l'app lo usa per tutte le chiamate successive. */
    @Column(name = "api_base_url")
    public String apiBaseUrl;

    @Enumerated(EnumType.STRING)
    public TenantStatus status;

    @Column(name = "created_at")
    public OffsetDateTime createdAt = OffsetDateTime.now();
}
