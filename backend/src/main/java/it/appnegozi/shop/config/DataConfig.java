package it.appnegozi.shop.config;

import it.appnegozi.shop.tenancy.TenantDataSources;
import it.appnegozi.shop.tenancy.TenantRoutingDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * L'unico DataSource dell'applicazione è quello che smista verso il database
 * del negozio. Spring Boot vede che esiste e non ne crea un altro; JdbcClient
 * e il gestore delle transazioni lo usano in automatico.
 */
@Configuration(proxyBeanMethods = false)
public class DataConfig {

    @Bean
    DataSource dataSource(TenantDataSources dataSources) {
        return new TenantRoutingDataSource(dataSources);
    }
}
