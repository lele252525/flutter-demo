package it.appnegozi.shop.erp.core;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Configurazione del gestionale. */
@Configuration(proxyBeanMethods = false)
public class ErpConfig {

    /** Ora del negozio (Italia): data e ora dei documenti. Nei test si sostituisce con un orologio fermo. */
    @Bean
    Clock erpClock() {
        return Clock.system(ZoneId.of("Europe/Rome"));
    }
}
