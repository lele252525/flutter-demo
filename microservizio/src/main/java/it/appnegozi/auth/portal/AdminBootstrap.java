package it.appnegozi.auth.portal;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import it.appnegozi.auth.config.AppConfig;
import it.appnegozi.auth.domain.PlatformAdmin;
import it.appnegozi.auth.repository.PlatformAdminRepository;
import it.appnegozi.auth.security.PasswordHasher;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.transaction.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Crea il PRIMO amministratore del portale, solo se non ne esiste nessuno.
 * Email e password arrivano dalla configurazione (in produzione da variabili
 * d'ambiente): dopo il primo avvio si possono togliere.
 */
@ApplicationScoped
public class AdminBootstrap {

    private final PlatformAdminRepository admins;
    private final PasswordHasher hasher;
    private final AppConfig.Portal config;

    public AdminBootstrap(PlatformAdminRepository admins, PasswordHasher hasher, AppConfig appConfig) {
        this.admins = admins;
        this.hasher = hasher;
        this.config = appConfig.portal();
    }

    @Transactional
    void onStart(@Observes @Priority(10) StartupEvent event) {
        if (admins.count() > 0) {
            return;
        }
        if (config.bootstrapAdminEmail().isEmpty() || config.bootstrapAdminPassword().isEmpty()) {
            Log.warn("Nessun amministratore del portale: imposta PORTAL_ADMIN_EMAIL e PORTAL_ADMIN_PASSWORD");
            return;
        }
        PlatformAdmin admin = new PlatformAdmin();
        admin.id = UUID.randomUUID();
        admin.email = config.bootstrapAdminEmail().get().trim().toLowerCase(Locale.ROOT);
        admin.displayName = "Amministratore";
        admin.passwordHash = hasher.hash(config.bootstrapAdminPassword().get());
        admin.role = PlatformAdmin.ROLE;
        admins.persist(admin);
        Log.infof("Creato il primo amministratore del portale: %s", admin.email);
    }
}
