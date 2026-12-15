package it.appnegozi.auth.domain;

import io.quarkus.security.jpa.Password;
import io.quarkus.security.jpa.Roles;
import io.quarkus.security.jpa.UserDefinition;
import io.quarkus.security.jpa.Username;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Amministratore della piattaforma: entra nel portale.
 * Le annotazioni @UserDefinition, @Username, @Password e @Roles dicono a
 * Quarkus come fare il login leggendo questa tabella (≈ un UserDetailsService
 * di Spring Security già pronto). La password è un hash bcrypt.
 */
@Entity
@Table(name = "platform_admin")
@UserDefinition
public class PlatformAdmin {

    public static final String ROLE = "admin";

    @Id
    public UUID id;

    @Username
    public String email;

    @Password
    @Column(name = "password_hash")
    public String passwordHash;

    @Column(name = "display_name")
    public String displayName;

    @Roles
    public String role;
}
