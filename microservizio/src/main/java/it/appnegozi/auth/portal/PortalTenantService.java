package it.appnegozi.auth.portal;

import io.quarkus.panache.common.Sort;
import it.appnegozi.auth.domain.AppUser;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.domain.Role;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.domain.TenantDatasource;
import it.appnegozi.auth.domain.TenantStatus;
import it.appnegozi.auth.repository.AppUserRepository;
import it.appnegozi.auth.repository.MembershipRepository;
import it.appnegozi.auth.repository.RefreshTokenRepository;
import it.appnegozi.auth.repository.TenantDatasourceRepository;
import it.appnegozi.auth.repository.TenantRepository;
import it.appnegozi.auth.security.SecretCipher;
import it.appnegozi.auth.service.TenantService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.regex.Pattern;

/** Gestione dei negozi dal portale (≈ un @Service di Spring). */
@ApplicationScoped
public class PortalTenantService {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9-]{3,40}$");
    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    private final TenantRepository tenants;
    private final TenantDatasourceRepository datasources;
    private final MembershipRepository memberships;
    private final AppUserRepository users;
    private final SecretCipher cipher;
    private final ProvisioningService provisioning;
    private final AuditService audit;

    private final RefreshTokenRepository refreshTokens;

    public PortalTenantService(TenantRepository tenants, TenantDatasourceRepository datasources,
                               MembershipRepository memberships, AppUserRepository users, SecretCipher cipher,
                               ProvisioningService provisioning, AuditService audit,
                               RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
        this.tenants = tenants;
        this.datasources = datasources;
        this.memberships = memberships;
        this.users = users;
        this.cipher = cipher;
        this.provisioning = provisioning;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- lettura

    @Transactional
    public List<Tenant> search(String query) {
        if (query == null || query.isBlank()) {
            return tenants.listAll(Sort.ascending("name"));
        }
        String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
        return tenants.list("lower(slug) like ?1 or lower(name) like ?1", Sort.ascending("name"), like);
    }

    @Transactional
    public List<Tenant> latest(int howMany) {
        return tenants.findAll(Sort.descending("createdAt")).page(0, howMany).list();
    }

    @Transactional
    public Tenant get(UUID id) {
        return tenants.findByIdOptional(id).orElseThrow(NotFoundException::new);
    }

    @Transactional
    public Optional<TenantDatasource> datasourceOf(UUID tenantId) {
        return datasources.findByIdOptional(tenantId);
    }

    @Transactional
    public List<Membership> staffOf(UUID tenantId) {
        return memberships.list("tenant.id = ?1 order by role, user.email", tenantId);
    }

    @Transactional
    public DashboardStats stats() {
        return new DashboardStats(
                tenants.count("status", TenantStatus.ACTIVE),
                tenants.count("status", TenantStatus.SUSPENDED),
                users.count(),
                users.count("enabled", false));
    }

    // ---------------------------------------------------------------- scrittura

    /**
     * Crea il negozio. Con {@code createDatabase} il database viene creato in
     * automatico sul server; altrimenti si usa quello indicato in {@code existing}.
     */
    @Transactional
    public Tenant create(TenantForm form, boolean createDatabase, DatasourceForm existing) {
        String slug = TenantService.normalizeSlug(form.slug());
        Map<String, String> errors = validate(form);
        if (!SLUG.matcher(slug).matches()) {
            errors.put("slug", "Da 3 a 40 caratteri: lettere minuscole, numeri e trattino");
        } else if (tenants.count("slug", slug) > 0) {
            errors.put("slug", "Codice già usato da un altro negozio");
        }
        if (!createDatabase) {
            errors.putAll(validateDatasource(existing, true));
        } else if (!provisioning.isEnabled()) {
            errors.put("database", "La creazione automatica non è attiva su questo server: collega un database esistente");
        }
        if (!errors.isEmpty()) {
            throw new PortalValidationException(errors);
        }

        DatasourceForm db = existing;
        if (createDatabase) {
            ProvisioningService.TenantDatabase created = provisioning.createDatabase(slug);
            db = new DatasourceForm(created.jdbcUrl(), created.username(), created.password());
        }

        Tenant tenant = new Tenant();
        tenant.id = UUID.randomUUID();
        tenant.slug = slug;
        apply(tenant, form);
        tenant.status = TenantStatus.ACTIVE;
        tenant.createdAt = OffsetDateTime.now();
        tenants.persist(tenant);

        TenantDatasource ds = new TenantDatasource();
        ds.tenantId = tenant.id;
        ds.jdbcUrl = db.jdbcUrl().trim();
        ds.dbUsername = db.username().trim();
        ds.dbPasswordEncrypted = cipher.encrypt(db.password());
        datasources.persist(ds);

        audit.record("NEGOZIO_CREATO", slug, tenant.name
                + (createDatabase ? " (database creato in automatico: " + ds.jdbcUrl + ")" : " (database esistente: " + ds.jdbcUrl + ")"));
        return tenant;
    }

    @Transactional
    public void update(UUID id, TenantForm form) {
        Map<String, String> errors = validate(form);
        if (!errors.isEmpty()) {
            throw new PortalValidationException(errors);
        }
        Tenant tenant = get(id);
        apply(tenant, form);
        audit.record("NEGOZIO_MODIFICATO", tenant.slug,
                "nome=" + tenant.name + ", colore=" + tenant.primaryColor
                        + ", moduli=" + String.join("+", tenant.modules) + ", backend=" + tenant.apiBaseUrl);
    }

    @Transactional
    public void setStatus(UUID id, TenantStatus status) {
        Tenant tenant = get(id);
        if (tenant.status != status) {
            tenant.status = status;
            audit.record(status == TenantStatus.SUSPENDED ? "NEGOZIO_SOSPESO" : "NEGOZIO_RIATTIVATO",
                    tenant.slug, null);
        }
    }

    @Transactional
    public void updateDatasource(UUID id, DatasourceForm form) {
        Tenant tenant = get(id);
        TenantDatasource ds = datasources.findByIdOptional(id).orElseGet(() -> {
            TenantDatasource created = new TenantDatasource();
            created.tenantId = id;
            return created;
        });
        boolean keepPassword = form.password() == null || form.password().isEmpty();
        Map<String, String> errors = validateDatasource(form, ds.dbPasswordEncrypted == null);
        if (!errors.isEmpty()) {
            throw new PortalValidationException(errors);
        }
        ds.jdbcUrl = form.jdbcUrl().trim();
        ds.dbUsername = form.username().trim();
        if (!keepPassword) {
            ds.dbPasswordEncrypted = cipher.encrypt(form.password());
        }
        datasources.persist(ds);
        audit.record("DATABASE_MODIFICATO", tenant.slug,
                ds.jdbcUrl + " utente " + ds.dbUsername + (keepPassword ? "" : ", password cambiata"));
    }

    /** Prova a collegarsi al database del negozio con le credenziali salvate. */
    @Transactional
    public ConnectionCheck checkConnection(UUID id) {
        TenantDatasource ds = datasources.findByIdOptional(id).orElse(null);
        if (ds == null) {
            return new ConnectionCheck(false, "Nessun database configurato");
        }
        Properties props = new Properties();
        props.setProperty("user", ds.dbUsername);
        props.setProperty("password", cipher.decrypt(ds.dbPasswordEncrypted));
        props.setProperty("connectTimeout", "5");
        try (Connection connection = DriverManager.getConnection(ds.jdbcUrl, props)) {
            var meta = connection.getMetaData();
            return new ConnectionCheck(true, "Collegamento riuscito: "
                    + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
        } catch (SQLException e) {
            return new ConnectionCheck(false, "Collegamento non riuscito: " + e.getMessage());
        }
    }

    @Transactional
    public void addStaff(UUID tenantId, String email, Role role) {
        Tenant tenant = get(tenantId);
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (role != Role.OWNER && role != Role.STAFF) {
            throw PortalValidationException.of("staffRole", "Ruolo non valido");
        }
        AppUser user = users.findByEmail(normalized).orElseThrow(() -> PortalValidationException.of(
                "staffEmail", "Nessun utente con questa email: crealo prima nella sezione Utenti"));
        if (memberships.count("user.id = ?1 and tenant.id = ?2", user.id, tenantId) > 0) {
            throw PortalValidationException.of("staffEmail", "Questo utente lavora già in questo negozio");
        }
        Membership membership = new Membership();
        membership.id = UUID.randomUUID();
        membership.user = user;
        membership.tenant = tenant;
        membership.role = role;
        memberships.persist(membership);
        audit.record("STAFF_AGGIUNTO", tenant.slug, user.email + " come " + role);
    }

    @Transactional
    public void removeStaff(UUID tenantId, UUID membershipId) {
        Membership membership = memberships.findByIdOptional(membershipId)
                .filter(m -> m.tenant.id.equals(tenantId))
                .orElseThrow(NotFoundException::new);
        memberships.delete(membership);
        // non lavora più qui: l'accesso automatico a questo negozio finisce subito
        refreshTokens.deleteByUserAndTenant(membership.user.id, membership.tenant.id);
        audit.record("STAFF_RIMOSSO", membership.tenant.slug, membership.user.email);
    }

    // ---------------------------------------------------------------- regole

    private static Map<String, String> validate(TenantForm form) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (form.name() == null || form.name().isBlank()) {
            errors.put("name", "Il nome è obbligatorio");
        } else if (form.name().trim().length() > 120) {
            errors.put("name", "Al massimo 120 caratteri");
        }
        if (form.primaryColor() == null || !COLOR.matcher(form.primaryColor().trim()).matches()) {
            errors.put("primaryColor", "Colore nel formato #RRGGBB");
        }
        if (!form.catalog() && !form.promotions()) {
            errors.put("modules", "Attiva almeno un modulo");
        }
        String url = form.apiBaseUrl() == null ? "" : form.apiBaseUrl().trim();
        if (!(url.startsWith("http://") || url.startsWith("https://")) || url.length() > 255) {
            errors.put("apiBaseUrl", "Indirizzo che inizia con http:// o https://");
        }
        return errors;
    }

    private static Map<String, String> validateDatasource(DatasourceForm form, boolean passwordRequired) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (form.jdbcUrl() == null || !form.jdbcUrl().trim().startsWith("jdbc:postgresql://")) {
            errors.put("jdbcUrl", "Indirizzo nel formato jdbc:postgresql://server:porta/database");
        }
        if (form.username() == null || form.username().isBlank()) {
            errors.put("dbUsername", "L'utente del database è obbligatorio");
        }
        if (passwordRequired && (form.password() == null || form.password().isEmpty())) {
            errors.put("dbPassword", "La password del database è obbligatoria");
        }
        return errors;
    }

    private static void apply(Tenant tenant, TenantForm form) {
        tenant.name = form.name().trim();
        tenant.primaryColor = form.primaryColor().trim().toUpperCase(Locale.ROOT);
        tenant.modules = form.modules();
        tenant.apiBaseUrl = form.apiBaseUrl().trim();
    }

    public record ConnectionCheck(boolean ok, String message) {
    }
}
