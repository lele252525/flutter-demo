package it.appnegozi.auth.portal;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;

/** Dati comuni a tutte le pagine; nei template si usa come {inject:portale.utente}. */
@Named("portale")
@RequestScoped
public class PortalContext {

    private final SecurityIdentity identity;

    public PortalContext(SecurityIdentity identity) {
        this.identity = identity;
    }

    public String getUtente() {
        return identity.isAnonymous() ? "" : identity.getPrincipal().getName();
    }
}
