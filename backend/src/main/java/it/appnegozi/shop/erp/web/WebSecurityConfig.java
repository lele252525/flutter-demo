package it.appnegozi.shop.erp.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

/**
 * Sicurezza del gestionale web (/gestionale/**): sessione sul server e
 * protezione CSRF sui moduli, come una classica applicazione Spring MVC.
 * Le API (/api/**) restano senza sessione, con il token (SecurityConfig).
 */
@Configuration(proxyBeanMethods = false)
public class WebSecurityConfig {

    public static final String LOGIN = "/gestionale/accesso";

    @Bean
    SecurityContextRepository webSecurityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    @Order(1)
    SecurityFilterChain webFilterChain(HttpSecurity http, SecurityContextRepository webSecurityContextRepository)
            throws Exception {
        http
                .securityMatcher("/gestionale/**")
                .securityContext(c -> c.securityContextRepository(webSecurityContextRepository))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(LOGIN, "/gestionale/static/**").permitAll()
                        // la pagina e il tema sono di tutti; il resto delle impostazioni solo del titolare
                        .requestMatchers(HttpMethod.GET, "/gestionale/impostazioni").hasAnyRole("OWNER", "STAFF")
                        .requestMatchers(HttpMethod.POST, "/gestionale/impostazioni/tema").hasAnyRole("OWNER", "STAFF")
                        .requestMatchers("/gestionale/impostazioni/**").hasRole("OWNER")
                        .anyRequest().hasAnyRole("OWNER", "STAFF"))
                .exceptionHandling(e -> e.authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint(LOGIN)))
                .logout(l -> l.logoutUrl("/gestionale/esci").logoutSuccessUrl(LOGIN + "?uscito"))
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; "
                                + "form-action 'self'; frame-ancestors 'none'")));
        return http.build();
    }
}
