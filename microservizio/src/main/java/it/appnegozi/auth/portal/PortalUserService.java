package it.appnegozi.auth.portal;

import io.quarkus.panache.common.Sort;
import it.appnegozi.auth.domain.AppUser;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.repository.AppUserRepository;
import it.appnegozi.auth.repository.MembershipRepository;
import it.appnegozi.auth.repository.RefreshTokenRepository;
import it.appnegozi.auth.security.PasswordHasher;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Gestione degli utenti commercianti (titolari e commessi) dal portale. */
@ApplicationScoped
public class PortalUserService {

    public static final int MIN_PASSWORD_LENGTH = 8;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final AppUserRepository users;
    private final MembershipRepository memberships;
    private final PasswordHasher hasher;
    private final AuditService audit;

    private final RefreshTokenRepository refreshTokens;

    public PortalUserService(AppUserRepository users, MembershipRepository memberships, PasswordHasher hasher,
                             AuditService audit, RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.memberships = memberships;
        this.hasher = hasher;
        this.audit = audit;
    }

    @Transactional
    public List<AppUser> search(String query) {
        if (query == null || query.isBlank()) {
            return users.listAll(Sort.ascending("email"));
        }
        String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
        return users.list("lower(email) like ?1 or lower(displayName) like ?1", Sort.ascending("email"), like);
    }

    @Transactional
    public AppUser get(UUID id) {
        return users.findByIdOptional(id).orElseThrow(NotFoundException::new);
    }

    @Transactional
    public List<Membership> membershipsOf(UUID userId) {
        return memberships.list("user.id = ?1 order by tenant.name", userId);
    }

    @Transactional
    public AppUser create(String email, String displayName, String password) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        Map<String, String> errors = new LinkedHashMap<>();
        if (!EMAIL.matcher(normalized).matches() || normalized.length() > 254) {
            errors.put("email", "Email non valida");
        } else if (users.findByEmail(normalized).isPresent()) {
            errors.put("email", "Esiste già un utente con questa email");
        }
        if (displayName != null && displayName.trim().length() > 120) {
            errors.put("displayName", "Al massimo 120 caratteri");
        }
        checkPassword(password, errors);
        if (!errors.isEmpty()) {
            throw new PortalValidationException(errors);
        }

        AppUser user = new AppUser();
        user.id = UUID.randomUUID();
        user.email = normalized;
        user.displayName = displayName == null || displayName.isBlank() ? null : displayName.trim();
        user.passwordHash = hasher.hash(password);
        user.enabled = true;
        user.createdAt = OffsetDateTime.now();
        users.persist(user);
        audit.record("UTENTE_CREATO", user.email, user.displayName);
        return user;
    }

    @Transactional
    public void setEnabled(UUID id, boolean enabled) {
        AppUser user = get(id);
        if (user.enabled != enabled) {
            user.enabled = enabled;
            if (!enabled) {
                refreshTokens.deleteByUser(user.id); // esce subito da tutti i telefoni
            }
            audit.record(enabled ? "UTENTE_RIATTIVATO" : "UTENTE_DISATTIVATO", user.email, null);
        }
    }

    @Transactional
    public void resetPassword(UUID id, String newPassword) {
        Map<String, String> errors = new LinkedHashMap<>();
        checkPassword(newPassword, errors);
        if (!errors.isEmpty()) {
            throw new PortalValidationException(errors);
        }
        AppUser user = get(id);
        user.passwordHash = hasher.hash(newPassword);
        refreshTokens.deleteByUser(user.id); // sui telefoni servirà la password nuova
        audit.record("PASSWORD_CAMBIATA", user.email, null); // mai la password nel registro
    }

    private static void checkPassword(String password, Map<String, String> errors) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            errors.put("password", "Almeno " + MIN_PASSWORD_LENGTH + " caratteri");
        } else if (password.length() > 72) {
            errors.put("password", "Al massimo 72 caratteri"); // limite di bcrypt
        }
    }
}
