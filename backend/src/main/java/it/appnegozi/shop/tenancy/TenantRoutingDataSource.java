package it.appnegozi.shop.tenancy;

import org.springframework.jdbc.datasource.AbstractDataSource;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Il DataSource che vede tutto il resto dell'applicazione (JdbcClient, transazioni).
 * Non è un database vero: a ogni richiesta di connessione guarda il negozio
 * corrente in {@link TenantContext} e passa la connessione del SUO database.
 * È lo stesso principio di AbstractRoutingDataSource di Spring, ma con le pool
 * create al volo invece che elencate all'avvio.
 */
public class TenantRoutingDataSource extends AbstractDataSource {

    private final TenantDataSources dataSources;

    public TenantRoutingDataSource(TenantDataSources dataSources) {
        this.dataSources = dataSources;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return dataSources.dataSourceFor(TenantContext.require().id()).getConnection();
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        throw new UnsupportedOperationException("Le credenziali arrivano dal catalogo, non dal chiamante");
    }
}
