package it.appnegozi.auth.service;

import it.appnegozi.auth.api.dto.AuthResponse;
import it.appnegozi.auth.api.dto.LoginRequest;
import it.appnegozi.auth.api.dto.TenantInfo;
import it.appnegozi.auth.domain.AppUser;
import it.appnegozi.auth.domain.Membership;
import it.appnegozi.auth.domain.Role;
import it.appnegozi.auth.domain.Tenant;
import it.appnegozi.auth.error.InvalidCredentialsException;
import it.appnegozi.auth.repository.AppUserRepository;
import it.appnegozi.auth.repository.MembershipRepository;
import it.appnegozi.auth.security.PasswordHasher;
import it.appnegozi.auth.security.TokenService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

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

    public AuthService(AppUserRepository users, MembershipRepository memberships, TenantService tenantService,
                       PasswordHasher passwordHasher, TokenService tokenService) {
        this.users = users;
        this.memberships = memberships;
        this.tenantService = tenantService;
        this.passwordHasher = passwordHasher;
        this.tokenService = tokenService;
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

        return tokenFor(user.id.toString(), chosen.tenant, chosen.role);
    }

    private AuthResponse tokenFor(String subject, Tenant tenant, Role role) {
        TokenService.IssuedToken token = tokenService.issue(subject, tenant, role);
        return AuthResponse.token(token.value(), token.expiresInSeconds(), role, TenantInfo.from(tenant));
    }
}
