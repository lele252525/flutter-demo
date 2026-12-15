package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.tenancy.TenantContextFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.UUID;

/**
 * Accesso al gestionale web. Analogia Java MVC: il controller del form di
 * login che mette l'utente in sessione; qui la password la controlla il
 * microservizio, e il token che restituisce viene verificato (firma,
 * scadenza, negozio) prima di fidarsi.
 */
@Controller
public class LoginController {

    private final AuthServiceClient auth;
    private final JwtDecoder jwtDecoder;
    private final SecurityContextRepository contextRepository;

    public LoginController(AuthServiceClient auth, JwtDecoder jwtDecoder, SecurityContextRepository webSecurityContextRepository) {
        this.auth = auth;
        this.jwtDecoder = jwtDecoder;
        this.contextRepository = webSecurityContextRepository;
    }

    @GetMapping(WebSecurityConfig.LOGIN)
    public String form() {
        return "gestionale/accesso";
    }

    @PostMapping(WebSecurityConfig.LOGIN)
    public String login(@RequestParam String email, @RequestParam String password,
                        @RequestParam(name = "negozio", required = false) String tenantSlug,
                        Model model, HttpServletRequest request, HttpServletResponse response) {
        model.addAttribute("email", email);
        AuthServiceClient.LoginResult result = auth.login(email.strip(), password, tenantSlug);
        if (result.shops() != null) {
            // lavora in più negozi: deve scegliere (la password va ridigitata: non la teniamo)
            model.addAttribute("shops", result.shops());
            return "gestionale/accesso";
        }
        if (result.accessToken() == null) {
            model.addAttribute("error", result.error());
            return "gestionale/accesso";
        }
        auth.revoke(result.refreshToken());

        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(result.accessToken());
        } catch (JwtException e) {
            model.addAttribute("error", "Accesso non valido");
            return "gestionale/accesso";
        }
        String role = jwt.getClaimAsString("role");
        if (!"OWNER".equals(role) && !"STAFF".equals(role)) {
            model.addAttribute("error", "Il gestionale è riservato a titolari e commessi");
            return "gestionale/accesso";
        }
        WebUser user = new WebUser(jwt.getSubject(), email.strip(),
                UUID.fromString(jwt.getClaimAsString(TenantContextFilter.CLAIM_TENANT_ID)),
                jwt.getClaimAsString(TenantContextFilter.CLAIM_TENANT_SLUG),
                result.tenantName() != null ? result.tenantName() : jwt.getClaimAsString(TenantContextFilter.CLAIM_TENANT_SLUG),
                role);

        // nuova sessione: un id di sessione vecchio non diventa mai "autenticato" (session fixation)
        request.getSession(true);
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return "redirect:/gestionale";
    }
}
