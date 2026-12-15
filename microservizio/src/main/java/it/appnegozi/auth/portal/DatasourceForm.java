package it.appnegozi.auth.portal;

/**
 * Collegamento a un database esistente.
 * La password vuota significa "lascia quella salvata" (in modifica).
 */
public record DatasourceForm(String jdbcUrl, String username, String password) {

    public static DatasourceForm empty() {
        return new DatasourceForm("", "", "");
    }
}
