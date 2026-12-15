package it.appnegozi.shop.tenancy;

/**
 * Tiene il negozio della richiesta in corso, per il solo thread che la sta servendo.
 * Lo imposta {@link TenantContextFilter} all'inizio della richiesta e lo
 * cancella alla fine: così due richieste di negozi diversi non si mescolano mai.
 */
public final class TenantContext {

    private static final ThreadLocal<CurrentTenant> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(CurrentTenant tenant) {
        CURRENT.set(tenant);
    }

    /** Il negozio corrente; errore se usato fuori da una richiesta autenticata. */
    public static CurrentTenant require() {
        CurrentTenant tenant = CURRENT.get();
        if (tenant == null) {
            throw new IllegalStateException("Nessun negozio nel contesto: accesso al database fuori da una richiesta");
        }
        return tenant;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
