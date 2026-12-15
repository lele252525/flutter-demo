package it.appnegozi.auth.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import it.appnegozi.auth.domain.AppUser;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class AppUserRepository implements PanacheRepositoryBase<AppUser, UUID> {

    public Optional<AppUser> findByEmail(String email) {
        return find("email", email).firstResultOptional();
    }
}
