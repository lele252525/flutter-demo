package it.appnegozi.shop.tenancy;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import it.appnegozi.shop.config.AppProperties;
import jakarta.annotation.PreDestroy;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registro delle connection pool: UNA per negozio, creata alla prima richiesta.
 * <ol>
 *   <li>chiede al microservizio dove sta il database del negozio;</li>
 *   <li>crea una piccola pool HikariCP (che chiude le connessioni inattive);</li>
 *   <li>aggiorna lo schema con Flyway (database/negozio), così ogni negozio
 *       è sempre all'ultima versione;</li>
 *   <li>tiene la pool in memoria per le richieste successive.</li>
 * </ol>
 */
@Component
public class TenantDataSources {

    private static final Logger LOG = LoggerFactory.getLogger(TenantDataSources.class);

    private final Map<UUID, HikariDataSource> pools = new ConcurrentHashMap<>();
    private final TenantDirectory directory;
    private final AppProperties.Tenancy settings;

    public TenantDataSources(TenantDirectory directory, AppProperties properties) {
        this.directory = directory;
        this.settings = properties.tenancy();
    }

    public HikariDataSource dataSourceFor(UUID tenantId) {
        // computeIfAbsent: se arrivano due richieste insieme, la pool viene creata una volta sola
        return pools.computeIfAbsent(tenantId, this::create);
    }

    private HikariDataSource create(UUID tenantId) {
        TenantDatasource info = directory.datasourceOf(tenantId);

        HikariConfig config = new HikariConfig();
        config.setPoolName("negozio-" + info.slug());
        config.setJdbcUrl(info.jdbcUrl());
        config.setUsername(info.username());
        config.setPassword(info.password());
        config.setMaximumPoolSize(settings.maxPoolSize());
        config.setMinimumIdle(0);           // negozio inattivo = nessuna connessione aperta
        config.setIdleTimeout(600_000);     // chiude le connessioni ferme da 10 minuti
        HikariDataSource dataSource = new HikariDataSource(config);

        try {
            migrate(dataSource, info.slug());
        } catch (RuntimeException e) {
            dataSource.close();
            throw e;
        }
        LOG.info("Database pronto per il negozio {}", info);
        return dataSource;
    }

    private void migrate(HikariDataSource dataSource, String slug) {
        List<String> locations = new ArrayList<>(List.of("classpath:db/negozio"));
        if (settings.demoData()) {
            locations.add("classpath:db/demo/" + slug);
        }
        Flyway.configure()
                .dataSource(dataSource)
                .locations(locations.toArray(String[]::new))
                // I dati demo sono V100: ogni nuova migrazione dello schema (V2, V3, ...) arriva
                // "dopo" e Flyway la rifiuterebbe. Solo per i negozi demo la lasciamo passare.
                .outOfOrder(settings.demoData())
                .load()
                .migrate();
    }

    @PreDestroy
    void closeAll() {
        pools.values().forEach(HikariDataSource::close);
    }
}
