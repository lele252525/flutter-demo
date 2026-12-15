package it.appnegozi.auth.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.domain.TenantStatus;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class MembershipRepository implements PanacheRepositoryBase<Membership, UUID> {

    /** I negozi attivi in cui l'utente lavora, in ordine alfabetico. */
    public List<Membership> findActiveByUser(UUID userId) {
        return list("user.id = ?1 and tenant.status = ?2 order by tenant.name", userId, TenantStatus.ACTIVE);
    }
}
