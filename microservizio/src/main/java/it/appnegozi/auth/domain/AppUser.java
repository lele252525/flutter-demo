package it.appnegozi.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Utente commerciante (titolare o commesso). */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    public UUID id;

    public String email;

    /** Hash bcrypt: la password in chiaro non viene mai salvata. */
    @Column(name = "password_hash")
    public String passwordHash;

    @Column(name = "display_name")
    public String displayName;

    public boolean enabled;
}
