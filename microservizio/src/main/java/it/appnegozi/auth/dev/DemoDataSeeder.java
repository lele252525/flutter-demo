package it.appnegozi.auth.dev;

import io.quarkus.arc.profile.UnlessBuildProfile;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import it.appnegozi.auth.config.AppConfig;
import it.appnegozi.auth.domain.AppUser;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.domain.Role;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.domain.TenantDatasource;
import it.appnegozi.auth.domain.TenantStatus;
import it.appnegozi.auth.repository.AppUserRepository;
import it.appnegozi.auth.repository.MembershipRepository;
import it.appnegozi.auth.repository.TenantDatasourceRepository;
import it.appnegozi.auth.repository.TenantRepository;
import it.appnegozi.auth.security.PasswordHasher;
import it.appnegozi.auth.security.SecretCipher;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.transaction.Transactional;

import java.util.UUID;

/**
 * Dati demo, caricati SOLO in sviluppo e nei test (mai in produzione).
 * Sono gli stessi negozi dell'app Flutter: OTTICAROSSI e BOUTIQUEANNA.
 */
@ApplicationScoped
@UnlessBuildProfile("prod")
public class DemoDataSeeder {

    public static final String DEMO_PASSWORD = "demo1234";

    private final TenantRepository tenants;
    private final TenantDatasourceRepository datasources;
    private final AppUserRepository users;
    private final MembershipRepository memberships;
    private final PasswordHasher hasher;
    private final SecretCipher cipher;
    private final AppConfig config;

    public DemoDataSeeder(TenantRepository tenants, TenantDatasourceRepository datasources, AppUserRepository users,
                          MembershipRepository memberships, PasswordHasher hasher, SecretCipher cipher,
                          AppConfig config) {
        this.tenants = tenants;
        this.datasources = datasources;
        this.users = users;
        this.memberships = memberships;
        this.hasher = hasher;
        this.cipher = cipher;
        this.config = config;
    }

    @Transactional
    void onStart(@Observes StartupEvent event) {
        if (tenants.count() > 0) {
            return;
        }
        Tenant ottica = tenant("otticarossi", "Ottica Rossi", "#1E5AA8", "catalog", "promotions");
        Tenant boutique = tenant("boutiqueanna", "Boutique Anna", "#B83280", "catalog");
        tenant("negoziochiuso", "Negozio sospeso", "#777777", "catalog").status = TenantStatus.SUSPENDED;

        AppUser titolare = user("titolare@demo.it", "Mario Rossi");
        AppUser staff = user("staff@demo.it", "Luca Bianchi");
        AppUser multi = user("multi@demo.it", "Anna Verdi");

        membership(titolare, ottica, Role.OWNER);
        membership(staff, ottica, Role.STAFF);
        membership(multi, ottica, Role.STAFF);
        membership(multi, boutique, Role.OWNER);

        Log.infof("Dati demo caricati: 3 negozi, 3 utenti (password '%s')", DEMO_PASSWORD);
    }

    private Tenant tenant(String slug, String name, String color, String... modules) {
        Tenant t = new Tenant();
        t.id = UUID.randomUUID();
        t.slug = slug;
        t.name = name;
        t.primaryColor = color;
        t.modules = modules;
        t.apiBaseUrl = config.dev().tenantApiBaseUrl();
        t.status = TenantStatus.ACTIVE;
        tenants.persist(t);

        TenantDatasource ds = new TenantDatasource();
        ds.tenantId = t.id;
        ds.jdbcUrl = "jdbc:postgresql://" + config.dev().tenantDbHost() + "/tenant_" + slug;
        ds.dbUsername = "tenant_" + slug;
        ds.dbPasswordEncrypted = cipher.encrypt("dev-" + slug);
        datasources.persist(ds);
        return t;
    }

    private AppUser user(String email, String name) {
        AppUser u = new AppUser();
        u.id = UUID.randomUUID();
        u.email = email;
        u.displayName = name;
        u.passwordHash = hasher.hash(DEMO_PASSWORD);
        u.enabled = true;
        users.persist(u);
        return u;
    }

    private void membership(AppUser user, Tenant tenant, Role role) {
        Membership m = new Membership();
        m.id = UUID.randomUUID();
        m.user = user;
        m.tenant = tenant;
        m.role = role;
        memberships.persist(m);
    }
}
