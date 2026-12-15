package it.appnegozi.shop.erp.web;

import java.io.Serializable;
import java.util.UUID;

/**
 * Chi è entrato nel gestionale web. Sta nella sessione HTTP (per questo è
 * Serializable), come l'utente in sessione di un'applicazione Java MVC.
 */
public record WebUser(String subject, String email, UUID tenantId, String tenantSlug, String tenantName,
                      String role) implements Serializable {

    public boolean isOwner() {
        return "OWNER".equals(role);
    }

    public String roleLabel() {
        return isOwner() ? "Titolare" : "Commesso";
    }
}
