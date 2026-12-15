# microservizio/ — autenticazione e indirizzamento

Java 21 + **Quarkus 4**. Fa due cose sole:

1. **Autentica:** il cliente con il codice del negozio (ospite), titolari e commessi con email e password. Restituisce un **token JWT** firmato con negozio e ruolo.
2. **Indirizza:** sa dove sta il database di ogni negozio e lo comunica (solo) al backend.

In più ha il **portale di amministrazione**: http://localhost:8081/portale
(in sviluppo `admin@demo.it` / `demo1234`), da cui si creano negozi, database,
titolari e commessi.

Endpoint, struttura dei pacchetti e confronto con Spring sono in
[docs/02-architettura.md](../docs/02-architettura.md#il-microservizio-di-autenticazione-quarkus).
Lo schema del database è in [`database/catalogo/`](../database/catalogo/).

## Requisiti

- **JDK 21.** Se `java -version` mostra un'altra versione, imposta il JDK 21 solo nel terminale corrente:

  ```powershell
  $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"
  ```

- **Docker Desktop avviato.**
  - In sviluppo usa il Postgres di `docker-compose.yml` (database `auth_catalog`, porta 5433): prima esegui `docker compose up -d` dalla cartella principale.
  - Nei test Quarkus avvia da solo un Postgres usa e getta (*Dev Services*).

## Comandi

```powershell
cd microservizio
.\mvnw.cmd quarkus:dev    # avvio in sviluppo su http://localhost:8081 (ricarica il codice a caldo)
.\mvnw.cmd test           # 39 test su un Postgres vero in Docker (anche con quarkus:dev acceso)
.\mvnw.cmd package        # crea target/quarkus-app/quarkus-run.jar
```

In modalità sviluppo:

- documentazione delle API: http://localhost:8081/q/swagger-ui
- stato del servizio: http://localhost:8081/q/health
- pannello Quarkus: http://localhost:8081/q/dev-ui
- JSON in `snake_case` (`primary_color`, `access_token`, `tenant_slug`)
- dati demo caricati in automatico (vedi [docs/03-modello-dati.md](../docs/03-modello-dati.md#dati-demo)), password `demo1234`

Prova veloce da PowerShell:

```powershell
Invoke-RestMethod http://localhost:8081/api/tenants/OTTICAROSSI
Invoke-RestMethod -Method Post http://localhost:8081/api/auth/login -ContentType 'application/json' -Body '{"email":"titolare@demo.it","password":"demo1234"}'
```

## Configurazione in produzione

In produzione i dati demo **non** vengono caricati e queste variabili d'ambiente
sono obbligatorie:

| Variabile | Contenuto |
|---|---|
| `CATALOG_DB_URL`, `CATALOG_DB_USER`, `CATALOG_DB_PASSWORD` | Connessione al database `auth_catalog` |
| `JWT_PRIVATE_KEY_LOCATION`, `JWT_PUBLIC_KEY_LOCATION` | File PEM della coppia di chiavi RSA che firma i token |
| `DATASOURCE_ENCRYPTION_KEY` | Chiave AES-256 in Base64 che cifra le password dei database dei negozi |
| `INTERNAL_API_KEY` | Chiave che il backend invia nell'header `X-Internal-Api-Key` |
| `PORTAL_SESSION_KEY` | Chiave (almeno 32 caratteri) che cifra il cookie di sessione del portale |
| `PORTAL_ADMIN_EMAIL`, `PORTAL_ADMIN_PASSWORD` | Primo amministratore del portale, creato solo se non ce n'è nessuno. Facoltative dopo il primo avvio |
| `DEFAULT_API_BASE_URL` | Facoltativa: backend proposto quando si crea un negozio |
| `PROVISIONING_ENABLED`, `PROVISIONING_DB_URL`, `PROVISIONING_DB_USER`, `PROVISIONING_DB_PASSWORD` | Facoltative: per creare i database dei negozi dal portale serve un utente Postgres con `CREATEDB` e `CREATEROLE` |

Le chiavi di sviluppo in `application.properties` valgono solo per i profili
`dev` e `test` e non vanno mai usate in produzione.
