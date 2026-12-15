package it.appnegozi.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Dove si trova il database di un negozio. La password è salvata cifrata. */
@Entity
@Table(name = "tenant_datasource")
public class TenantDatasource {

    @Id
    @Column(name = "tenant_id")
    public UUID tenantId;

    @Column(name = "jdbc_url")
    public String jdbcUrl;

    @Column(name = "db_username")
    public String dbUsername;

    /** Cifrata con AES-256-GCM: vedi SecretCipher. */
    @Column(name = "db_password_enc")
    public String dbPasswordEncrypted;
}
