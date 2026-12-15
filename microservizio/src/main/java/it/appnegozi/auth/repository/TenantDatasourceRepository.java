package it.appnegozi.auth.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import it.appnegozi.auth.domain.TenantDatasource;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class TenantDatasourceRepository implements PanacheRepositoryBase<TenantDatasource, UUID> {
}
