package it.appnegozi.auth.service;

import it.appnegozi.auth.api.dto.AuthResponse;
import it.appnegozi.auth.api.dto.LoginRequest;
import it.appnegozi.auth.api.dto.TenantInfo;
import it.appnegozi.auth.domain.AppUser;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.domain.RefreshToken;
import it.appnegozi.auth.domain.Role;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.domain.TenantStatus;
import it.appnegozi.auth.config.AppConfig;
import it.appnegozi.auth.error.InvalidCredentialsException;
import it.appnegozi.auth.error.SessionExpiredException;
import it.appnegozi.auth.repository.AppUserRepository;
import it.appnegozi.auth.repository.MembershipRepository;
import it.appnegozi.auth.repository.RefreshTokenRepository;
import it.appnegozi.auth.security.PasswordHasher;
import it.appnegozi.auth.security.RefreshTokens;
import it.appnegozi.auth.security.TokenService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Logica di autenticazione (≈ un @Service di Spring). */
@ApplicationScoped
public class AuthService {

    private final AppUserRepository users;
    private final MembershipRepository memberships;
    private final TenantService tenantService;
    private final PasswordHasher passwordHasher;
    private final TokenService tokenService;
    private final RefreshTokenRepository refreshTokens;
    private final RefreshTokens refreshTokenGenerator;
    private final AppConfig config;

    public AuthService(AppUserRepository users, MembershipRepository memberships, TenantService tenantService,
                       PasswordHasher passwordHasher, TokenService tokenService,
                       RefreshTokenRepository refreshTokens, RefreshTokens refreshTokenGenerator, AppConfig config) {
        this.users = users;
        this.memberships = memberships;
        this.tenantService = tenantService;
        this.passwordHasher = passwordHasher;
        this.tokenService = tokenService;
        this.refreshTokens = refreshTokens;
        this.refreshTokenGenerator = refreshTokenGenerator;
        this.config = config;
    }

    /** Il cliente inserisce il codice del negozio ed entra come ospite. */
    @Transactional
    public AuthResponse guest(String slug) {
        Tenant tenant = tenantService.findActiveBySlug(slug);
        String subject = "guest:" + UUID.randomUUID();
        return tokenFor(subject, tenant, Role.CUSTOMER);
    }

    /** Titolare o commesso: email + password, eventualmente con il negozio scelto. */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Optional<AppUser> found = users.findByEmail(email);

        if (found.isEmpty()) {
            passwordHasher.simulateCheck(request.password());
            throw new InvalidCredentialsException();
        }
        AppUser user = found.get();
        if (!passwordHasher.matches(request.password(), user.passwordHash) || !user.enabled) {
            throw new InvalidCredentialsException();
        }

        List<Membership> active = memberships.findActiveByUser(user.id);
        if (active.isEmpty()) {
            throw new InvalidCredentialsException();
        }

        Membership chosen;
        if (request.tenantSlug() != null && !request.tenantSlug().isBlank()) {
            String slug = TenantService.normalizeSlug(request.tenantSlug());
            chosen = active.stream()
                    .filter(m -> m.tenant.slug.equals(slug))
                    .findFirst()
                    .orElseThrow(InvalidCredentialsException::new);
        } else if (active.size() == 1) {
            chosen = active.getFirst();
        } else {
            // Lavora in più negozi: l'app mostra la lista e ripete il login con tenantSlug
            return AuthResponse.selection(active.stream().map(m -> TenantInfo.from(m.tenant)).toList());
        }

        // Accesso automatico per i prossimi 30 giorni su questo dispositivo
        refreshTokens.deleteExpired(user.id);
        String refreshToken = refreshTokenGenerator.newToken();
        RefreshToken stored = new RefreshToken();
        stored.user = user;
        stored.tenant = chosen.tenant;
        stored.tokenHash = refreshTokenGenerator.hash(refreshToken);
        stored.expiresAt = OffsetDateTime.now().plus(config.jwt().merchantRefreshTtl());
        refreshTokens.persist(stored);

        return tokenFor(user.id.toString(), chosen.tenant, chosen.role)
                .withRefresh(refreshToken, config.jwt().merchantRefreshTtl().toSeconds());
    }

    /**
     * L'app si riapre da sola: con il gettone di rinnovo riceve un nuovo token,
     * senza password. Si ricontrolla tutto: utente attivo, ancora nello staff
     * del negozio, negozio attivo. La scadenza del gettone NON si allunga.
     * (Se il gettone non vale più lo si cancella: dontRollbackOn evita che
     * l'errore annulli la cancellazione.)
     */
    @Transactional(dontRollbackOn = SessionExpiredException.class)
    public AuthResponse refresh(String refreshToken) {
        RefreshToken stored = refreshTokens.findByHash(refreshTokenGenerator.hash(refreshToken))
                .orElseThrow(SessionExpiredException::new);
        OffsetDateTime now = OffsetDateTime.now();
        if (stored.expiresAt.isBefore(now)) {
            refreshTokens.delete(stored);
            throw new SessionExpiredException();
        }
        AppUser user = stored.user;
        Membership membership = memberships.findActiveByUser(user.id).stream()
                .filter(m -> m.tenant.id.equals(stored.tenant.id))
                .findFirst()
                .orElse(null);
        if (!user.enabled || membership == null || membership.tenant.status != TenantStatus.ACTIVE) {
            refreshTokens.delete(stored);
            throw new SessionExpiredException();
        }
        // Il ruolo è quello di adesso: se nel portale è stato cambiato, vale il nuovo
        long remaining = Duration.between(now, stored.expiresAt).toSeconds();
        return tokenFor(user.id.toString(), membership.tenant, membership.role)
                .withRefresh(null, remaining);
    }

    /** "Esci" nell'app: il gettone di quel dispositivo smette di valere. */
    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.findByHash(refreshTokenGenerator.hash(refreshToken)).ifPresent(refreshTokens::delete);
    }

    private AuthResponse tokenFor(String subject, Tenant tenant, Role role) {
        TokenService.IssuedToken token = tokenService.issue(subject, tenant, role);
        return AuthResponse.token(token.value(), token.expiresInSeconds(), role, TenantInfo.from(tenant));
    }
}
