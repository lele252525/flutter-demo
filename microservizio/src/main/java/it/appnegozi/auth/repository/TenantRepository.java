package it.appnegozi.auth.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.domain.TenantStatus;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

/** Accesso ai negozi (≈ uno @Repository di Spring Data). */
@ApplicationScoped
public class TenantRepository implements PanacheRepositoryBase<Tenant, UUID> {

    public Optional<Tenant> findActiveBySlug(String slug) {
        return find("slug = ?1 and status = ?2", slug, TenantStatus.ACTIVE).firstResultOptional();
    }

    public Optional<Tenant> findActiveById(UUID id) {
        return find("id = ?1 and status = ?2", id, TenantStatus.ACTIVE).firstResultOptional();
    }
}
