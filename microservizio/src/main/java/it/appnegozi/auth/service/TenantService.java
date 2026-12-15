package it.appnegozi.auth.service;

import it.appnegozi.auth.api.dto.DatasourceInfo;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.error.TenantNotFoundException;
import it.appnegozi.auth.repository.TenantDatasourceRepository;
import it.appnegozi.auth.repository.TenantRepository;
import it.appnegozi.auth.security.SecretCipher;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** Logica sui negozi: trovarli dal codice e sapere dove sta il loro database. */
@ApplicationScoped
public class TenantService {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9-]{3,40}$");

    private final TenantRepository tenants;
    private final TenantDatasourceRepository datasources;
    private final SecretCipher cipher;

    public TenantService(TenantRepository tenants, TenantDatasourceRepository datasources, SecretCipher cipher) {
        this.tenants = tenants;
        this.datasources = datasources;
        this.cipher = cipher;
    }

    /** "  OtticaRossi " → "otticarossi". Il cliente può scrivere il codice come vuole. */
    public static String normalizeSlug(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    public Tenant findActiveBySlug(String rawSlug) {
        String slug = normalizeSlug(rawSlug);
        if (!SLUG.matcher(slug).matches()) {
            throw new TenantNotFoundException(slug);
        }
        return tenants.findActiveBySlug(slug).orElseThrow(() -> new TenantNotFoundException(slug));
    }

    /** Per l'API interna: indirizzo e credenziali (decifrate) del database del negozio. */
    public DatasourceInfo datasourceOf(UUID tenantId) {
        Tenant tenant = tenants.findActiveById(tenantId)
                .orElseThrow(() -> new TenantNotFoundException(tenantId.toString()));
        var ds = datasources.findByIdOptional(tenantId)
                .orElseThrow(() -> new TenantNotFoundException(tenantId.toString()));
        return new DatasourceInfo(tenant.id, tenant.slug, ds.jdbcUrl, ds.dbUsername,
                cipher.decrypt(ds.dbPasswordEncrypted));
    }
}
