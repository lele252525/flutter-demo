package it.appnegozi.auth.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import it.appnegozi.auth.domain.AuditEvent;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class AuditEventRepository implements PanacheRepository<AuditEvent> {

    public List<AuditEvent> latest(int howMany) {
        return findAll(Sort.descending("occurredAt", "id")).page(Page.ofSize(howMany)).list();
    }
}
