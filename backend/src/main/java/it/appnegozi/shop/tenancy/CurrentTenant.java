package it.appnegozi.shop.tenancy;

import java.util.UUID;

/** Il negozio della richiesta in corso, letto dal token. */
public record CurrentTenant(UUID id, String slug) {
}
