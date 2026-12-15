package it.appnegozi.auth.api;

import it.appnegozi.auth.api.dto.AuthResponse;
import it.appnegozi.auth.api.dto.GuestRequest;
import it.appnegozi.auth.api.dto.LoginRequest;
import it.appnegozi.auth.api.dto.RefreshRequest;
import it.appnegozi.auth.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/auth")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {

    private final AuthService authService;

    public AuthResource(AuthService authService) {
        this.authService = authService;
    }

    /** Accesso cliente come ospite, con il solo codice del negozio. */
    @POST
    @Path("/guest")
    public AuthResponse guest(@Valid @NotNull GuestRequest request) {
        return authService.guest(request.slug());
    }

    /** Accesso titolare / commesso. */
    @POST
    @Path("/login")
    public AuthResponse login(@Valid @NotNull LoginRequest request) {
        return authService.login(request);
    }

    /** Titolare / commesso: nuovo token con il gettone di rinnovo, senza password. */
    @POST
    @Path("/refresh")
    public AuthResponse refresh(@Valid @NotNull RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    /** Uscita: il gettone di rinnovo del dispositivo smette di valere. Risponde 204. */
    @POST
    @Path("/logout")
    public void logout(@Valid @NotNull RefreshRequest request) {
        authService.logout(request.refreshToken());
    }
}
