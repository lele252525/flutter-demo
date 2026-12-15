package it.appnegozi.auth.portal;

import io.quarkus.security.identity.SecurityIdentity;
import it.appnegozi.auth.domain.AuditEvent;
import it.appnegozi.auth.repository.AuditEventRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/** Registro attività: ogni modifica fatta dal portale lascia una traccia. */
@ApplicationScoped
public class AuditService {

    private final AuditEventRepository events;
    private final SecurityIdentity identity;

    public AuditService(AuditEventRepository events, SecurityIdentity identity) {
        this.events = events;
        this.identity = identity;
    }

    /** Da chiamare dentro la stessa transazione della modifica: o si salvano entrambe, o nessuna. */
    @Transactional(Transactional.TxType.MANDATORY)
    public void record(String action, String target, String details) {
        AuditEvent event = new AuditEvent();
        event.occurredAt = OffsetDateTime.now();
        event.actor = identity.isAnonymous() ? "sistema" : identity.getPrincipal().getName();
        event.action = action;
        event.target = target;
        event.details = details;
        events.persist(event);
    }

    @Transactional
    public List<AuditEvent> latest(int howMany) {
        return events.latest(howMany);
    }
}
