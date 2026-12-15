package it.appnegozi.auth.portal;

import io.quarkus.logging.Log;
import it.appnegozi.auth.config.AppConfig;
import jakarta.enterprise.context.ApplicationScoped;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Base64;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Crea il database di un nuovo negozio sul server Postgres:
 * un utente dedicato con password casuale e un database di sua proprietà,
 * a cui nessun altro può collegarsi. Le tabelle le crea poi il backend
 * (Flyway, database/negozio) alla prima richiesta del negozio.
 */
@ApplicationScoped
public class ProvisioningService {

    private static final Pattern JDBC_URL = Pattern.compile("^(jdbc:postgresql://[^/]+/)([^?]*)(\\?.*)?$");
    private static final String DUPLICATE_OBJECT = "42710";
    private static final String DUPLICATE_DATABASE = "42P04";

    private final AppConfig.Provisioning config;
    private final SecureRandom random = new SecureRandom();

    public ProvisioningService(AppConfig appConfig) {
        this.config = appConfig.provisioning();
    }

    public boolean isEnabled() {
        return config.enabled() && config.adminJdbcUrl().isPresent();
    }

    /** Nome del database e dell'utente: "ottica-rossi" → "tenant_ottica_rossi". */
    public static String databaseName(String slug) {
        return "tenant_" + slug.replace('-', '_');
    }

    public TenantDatabase createDatabase(String slug) {
        if (!isEnabled()) {
            throw new IllegalStateException("Creazione automatica dei database non attiva");
        }
        String name = databaseName(slug);
        String password = randomPassword();

        try (Connection connection = adminConnection(); Statement sql = connection.createStatement()) {
            // name e password contengono solo [a-z0-9_] e [A-Za-z0-9_-]: nessun rischio di SQL injection
            sql.execute("create role \"" + name + "\" login password '" + password + "'");
            try {
                sql.execute("create database \"" + name + "\" owner \"" + name + "\"");
                sql.execute("revoke connect on database \"" + name + "\" from public");
            } catch (SQLException e) {
                sql.execute("drop role if exists \"" + name + "\"");
                throw e;
            }
        } catch (SQLException e) {
            if (DUPLICATE_OBJECT.equals(e.getSQLState()) || DUPLICATE_DATABASE.equals(e.getSQLState())) {
                throw PortalValidationException.of("slug", "Sul server esiste già un database " + name);
            }
            Log.error("Creazione del database " + name + " non riuscita", e);
            throw PortalValidationException.of("database",
                    "Creazione del database non riuscita: " + e.getMessage());
        }
        Log.infof("Creato il database %s", name);
        return new TenantDatabase(jdbcUrlFor(name), name, password);
    }

    /** Stesso server del collegamento amministrativo, database del negozio. */
    String jdbcUrlFor(String databaseName) {
        Matcher m = JDBC_URL.matcher(config.adminJdbcUrl().orElseThrow());
        if (!m.matches()) {
            throw new IllegalStateException("app.provisioning.admin-jdbc-url non valido");
        }
        return m.group(1) + databaseName;
    }

    private Connection adminConnection() throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", config.adminUsername().orElse("postgres"));
        props.setProperty("password", config.adminPassword().orElse(""));
        props.setProperty("connectTimeout", "5");
        Connection connection = DriverManager.getConnection(config.adminJdbcUrl().orElseThrow(), props);
        connection.setAutoCommit(true); // "create database" non può stare in una transazione
        return connection;
    }

    private String randomPassword() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record TenantDatabase(String jdbcUrl, String username, String password) {
    }
}
