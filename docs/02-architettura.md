# 2. Architettura

## Visione d'insieme

La repository è divisa in **cartelle per responsabilità**:

| Cartella | Responsabilità | Tecnologia |
|---|---|---|
| [`app/`](../app/) | App mobile per clienti e commercianti | Flutter (Dart) |
| [`microservizio/`](../microservizio/) | **Autenticazione e indirizzamento**: chi sei, in quale negozio, dove sta il suo database | Java 21 + **Quarkus** (usato solo qui) |
| [`backend/`](../backend/) | API di business dei negozi: prodotti, categorie, promozioni | Java 21 + **Spring Boot 4** |
| [`database/`](../database/) | Schema SQL di tutti i database (migrazioni Flyway) | PostgreSQL |
| [`docs/`](./) | Documentazione | Markdown |

```mermaid
flowchart LR
  APP["App Flutter<br/>(Android / iOS)"]
  subgraph Server
    MS["microservizio/<br/>Quarkus<br/>auth + indirizzamento"]
    BE["backend/<br/>Spring Boot 4<br/>multi-tenant"]
  end
  subgraph Postgres["Server PostgreSQL"]
    CAT[("auth_catalog")]
    T1[("tenant_otticarossi")]
    T2[("tenant_boutiqueanna")]
  end
  FCM["Firebase Cloud<br/>Messaging"]

  APP -- "1. codice / login" --> MS
  MS --> CAT
  APP -- "2. chiamate con token JWT<br/>(su api_base_url)" --> BE
  BE -- "chiave pubblica (JWKS)<br/>+ indirizzo DB (API interna)" --> MS
  BE --> T1
  BE --> T2
  BE --> FCM
  FCM -.-> APP
```

**Principi guida:**

- L'app parla **solo** con microservizio e backend: non si collega **mai** a un database e non contiene credenziali.
- Tutto ciò che cambia da negozio a negozio (marchio, moduli, contenuti) sta nei **dati**, non nel codice: un nuovo negozio si attiva senza pubblicare l'app.
- Lo schema dei database sta solo in `database/`: microservizio e backend lo applicano con Flyway.

## Multitenancy

### Strategia: un database per negozio, sullo stesso server

```
Server PostgreSQL (uno solo, all'inizio)
├── auth_catalog          ← solo il microservizio: negozi, indirizzi dei DB, utenti, ruoli
├── tenant_otticarossi    ← dati del negozio, con un utente Postgres dedicato
├── tenant_boutiqueanna
└── ...
```

| Alternativa | Isolamento | Costo e gestione | Scelta |
|---|---|---|---|
| Un database unico con `tenant_id` su ogni riga | Dipende dal codice (o dalla RLS): un errore mostra i dati di un altro negozio | Il più semplice | ❌ non rispetta "ogni negozio ha il suo database" |
| **Un database per negozio sullo stesso server** | Forte: utenti Postgres diversi, un negozio non può aprire il database di un altro | Un solo server da gestire; backup ed export per negozio facili | ✅ **scelta attuale** |
| Un server Postgres per negozio | Massimo | Costoso e pesante da gestire | Solo per un negozio molto grande, più avanti |

Il passaggio da "stesso server" a "server dedicato" non richiede modifiche al
codice: si sposta il database e si aggiorna `tenant_datasource` nel catalogo.

### Il catalogo: Postgres, non MariaDB

Il catalogo usa **PostgreSQL** come i database dei negozi: un solo motore da
installare, monitorare e salvare, e gli stessi strumenti per tutto. MariaDB
funzionerebbe, ma aggiungerebbe un secondo database da gestire senza vantaggi.

### Come una richiesta arriva al database giusto

1. Il cliente inserisce il codice (es. `OTTICAROSSI`): l'app chiama `POST /api/auth/guest` sul microservizio.
2. Il microservizio cerca il negozio nel catalogo e restituisce un **token JWT** firmato con `tenant_id`, `role` e la configurazione pubblica del negozio, tra cui `apiBaseUrl`.
3. L'app chiama il backend all'indirizzo `apiBaseUrl`, con il token nell'header `Authorization: Bearer ...`.
4. Il backend verifica la firma del token con la **chiave pubblica** del microservizio (`/.well-known/jwks.json`) e legge il `tenant_id`. Il negozio lo decide il token, **mai** un parametro inviato dall'app.
5. Il backend chiede al microservizio (API interna) dove si trova il database di quel negozio, apre una piccola connection pool dedicata e la tiene in cache.

### Backend: uno solo, multi-tenant

Un solo backend Spring Boot 4 serve tutti i negozi:

- **Senza stato in memoria:** sotto carico si avviano più copie dietro un bilanciatore.
- **Una connection pool per negozio**, aperta alla prima richiesta e chiusa se il negozio resta inattivo.
- **Un negozio molto grande** può avere una copia dedicata del backend: basta cambiare il suo `api_base_url` nel catalogo e l'app la seguirà da sola.

## Il microservizio di autenticazione (Quarkus)

| Endpoint | Chi lo usa | Cosa fa |
|---|---|---|
| `GET /api/tenants/{slug}` | App | Configurazione pubblica del negozio (nome, colore, moduli, `apiBaseUrl`) |
| `POST /api/auth/guest` | App (cliente) | `{slug}` → token con ruolo `CUSTOMER` (validità 30 giorni) |
| `POST /api/auth/login` | App (titolare, commesso) | `{email, password, tenantSlug?}` → token `OWNER`/`STAFF` (8 ore). Se l'utente lavora in più negozi risponde `tenantSelectionRequired: true` con l'elenco, e l'app ripete il login con `tenantSlug` |
| `POST /api/auth/refresh` | App (titolare, commesso) | `{refresh_token}` → nuovo token senza password, finché il gettone di rinnovo vale (30 giorni dal login, D29) |
| `POST /api/auth/logout` | App (titolare, commesso) | `{refresh_token}` → il gettone smette di valere (204) |
| `GET /.well-known/jwks.json` | Backend | Chiave pubblica per verificare i token |
| `GET /internal/tenants/{id}/datasource` | Solo backend, header `X-Internal-Api-Key` | Indirizzo e credenziali del database del negozio |
| `/q/health`, `/q/openapi`, `/q/swagger-ui` (solo sviluppo) | Monitoraggio, sviluppatori | Stato del servizio e documentazione delle API |

Struttura del codice (`it.appnegozi.auth`), con l'equivalente in Spring:

| Pacchetto | Contenuto | In Spring sarebbe |
|---|---|---|
| `api/` | Resource JAX-RS e DTO (`record`) | `@RestController` |
| `service/` | Logica: `AuthService`, `TenantService` | `@Service` |
| `repository/` | Accesso ai dati con Panache | `JpaRepository` |
| `domain/` | Entità JPA | `@Entity` |
| `security/` | Firma JWT, bcrypt, cifratura AES | Spring Security |
| `error/` | Eccezioni e `ExceptionMapper` | `@ControllerAdvice` |
| `config/` | `@ConfigMapping` | `@ConfigurationProperties` |
| `portal/` | Portale di amministrazione: controller, servizi, creazione dei database | `@Controller` + `@Service` |
| `dev/` | Dati demo, solo in sviluppo e test | `CommandLineRunner` con `@Profile("dev")` |

### Il portale di amministrazione (`/portale`)

Il microservizio ha anche un **sito web** per chi gestisce la piattaforma
(D25–D28): `http://localhost:8081/portale`, in sviluppo `admin@demo.it` / `demo1234`.

| Pagina | Cosa si fa |
|---|---|
| Cruscotto | Numeri della piattaforma, ultimi negozi, ultime modifiche |
| Negozi | Cerca; crea (con database creato in automatico o uno esistente); modifica nome, colore, moduli, backend; sospendi/riattiva; cambia e **verifica** il collegamento al database; aggiungi o togli titolari e commessi |
| Utenti | Cerca; crea titolari e commessi; disattiva/riattiva; cambia password; vedi in quali negozi lavorano |
| Registro attività | Ogni modifica con data, autore e oggetto |

È un MVC classico, come Spring MVC + Thymeleaf:

| Portale (Quarkus) | In Spring sarebbe |
|---|---|
| `portal/Portal*Resource` con `@Produces(TEXT_HTML)` | `@Controller` che restituisce una vista |
| `@CheckedTemplate` + file in `templates/` (Qute) | Template Thymeleaf, ma controllati **in compilazione** |
| `quarkus-security-jpa` + `PlatformAdmin` | `UserDetailsService` su una tabella |
| `quarkus.http.auth.form.*` | `formLogin()` |
| `quarkus-rest-csrf` | Protezione CSRF di Spring Security |
| POST → `303 See Other` → GET | Pattern Post/Redirect/Get |

Il portale e le API dell'app hanno sicurezze separate: `/portale/*` richiede
il ruolo `admin` con il cookie di sessione; `/api/*` usa i token JWT.

Tutto il JSON (microservizio e backend) è in `snake_case`, come i modelli dell'app
(`primary_color`, `api_base_url`, `access_token`, `tenant_selection_required`).

## Il backend dei negozi (Spring Boot 4)

| Componente | Ruolo | Analogia |
|---|---|---|
| `SecurityConfig` | Verifica il token (firma con la chiave JWKS, scadenza, emittente, destinatario, `tenant_id`) e trasforma `groups` in ruoli `ROLE_OWNER`… | Spring Security classico, ma senza sessioni |
| `TenantContextFilter` | Legge il negozio dal token e lo mette nel `TenantContext` (un `ThreadLocal`) per la durata della richiesta | Come un filtro che imposta l'utente corrente |
| `TenantDataSources` | Una pool HikariCP per negozio, creata alla prima richiesta; applica Flyway al database del negozio | Una mappa di DataSource |
| `TenantRoutingDataSource` | L'unico `DataSource` visto da Spring: passa la connessione del database del negozio corrente | `AbstractRoutingDataSource` |
| `CatalogRepository` | SQL esplicito con `JdbcClient`, senza filtri per negozio | `JdbcTemplate` |

Si usa `JdbcClient` e non JPA: Hibernate all'avvio vuole collegarsi a **un**
database, mentre qui il database si sceglie a ogni richiesta.

| Endpoint | Ruoli |
|---|---|
| `GET /api/products`, `/api/categories`, `/api/promotions` | tutti (cliente compreso) |
| `GET /api/manage/products` (anche nascosti), `POST /api/manage/products` | OWNER, STAFF |

## Avvio in sviluppo

```powershell
docker compose up -d                            # Postgres su 5433, con catalogo e database demo
cd microservizio; .\mvnw.cmd quarkus:dev        # porta 8081
cd backend; .\mvnw.cmd spring-boot:run          # porta 8082
```

Porte scelte per non entrare in conflitto con altri programmi del PC (5432 e 8080
sono già occupate). Dall'emulatore Android il PC è `10.0.2.2`: per questo nel
catalogo di sviluppo `api_base_url` è `http://10.0.2.2:8082`.

> In sviluppo il microservizio genera nuove chiavi a ogni riavvio: i token emessi
> prima non sono più validi e l'app deve rifare l'accesso.

## Flussi principali

### Cliente: primo accesso con QR o codice

```mermaid
sequenceDiagram
  actor C as Cliente
  participant A as App
  participant M as Microservizio
  participant B as Backend
  C->>A: Scansiona il QR / inserisce OTTICAROSSI
  A->>M: POST /api/auth/guest {slug}
  M-->>A: token CUSTOMER + negozio (colore, moduli, apiBaseUrl)
  A->>A: applica il tema, salva token e negozio sul dispositivo
  A->>B: GET {apiBaseUrl}/api/products (Bearer token)
  B-->>A: prodotti visibili del negozio
  A-->>C: Home del negozio
```

- Il QR contiene un link del tipo `https://<dominio>/s/OTTICAROSSI`. Se l'app è installata lo apre direttamente (App Links su Android, Universal Links su iOS). Altrimenti una pagina web rimanda agli store.
- Il cliente ospite potrà **registrarsi in seguito**; i suoi dati staranno nel database del negozio.

### Titolare: primo accesso

- **Nella PoC e nell'MVP** il negozio viene creato dallo sviluppatore: inserisce il negozio nel catalogo, crea il suo database e l'utente titolare.
- In futuro: registrazione self-service del negozio con prova gratuita.

### Invito di un commesso *(MVP)*

Il titolare inserisce l'email del commesso. Il microservizio crea un invito con
scadenza e invia l'email; il commesso imposta la password e ottiene la
membership `STAFF`.

### Invio di una promozione con notifica push *(MVP)*

```mermaid
sequenceDiagram
  actor St as Staff
  participant A as App
  participant B as Backend
  participant F as Firebase Cloud Messaging
  St->>A: Crea la promo e preme "Pubblica e notifica"
  A->>B: POST /api/promotions/{id}/notify (Bearer token)
  B->>B: verifica il ruolo OWNER/STAFF dal token
  B->>F: invia al topic tenant_<id>
  F-->>A: notifica sui telefoni dei clienti
```

Le credenziali Firebase stanno **solo** nel backend, mai nell'app.

### Importazione del catalogo dal gestionale

- **MVP:** il titolare carica un **CSV o Excel** esportato dal gestionale. Il backend lo valida e aggiorna i prodotti usando il codice articolo (`sku`) come chiave: aggiorna quelli esistenti e crea i nuovi.
- **Più avanti:** connettori dedicati per i gestionali dei clienti reali. Ogni prodotto registra `source` (es. `manual`, `csv`, `<nome gestionale>`) ed `external_id`.

## L'app Flutter (`app/`)

### Pacchetti principali

| Ambito | Pacchetto |
|---|---|
| Chiamate HTTP | `dio` (con il token JWT in ogni richiesta) |
| Token sicuro | `flutter_secure_storage` |
| Stato | `flutter_riverpod` (+ `riverpod_annotation`) |
| Navigazione | `go_router` |
| Modelli immutabili e JSON | `freezed`, `json_serializable` |
| Notifiche | `firebase_core`, `firebase_messaging` |
| Scansione QR | `mobile_scanner` |
| Immagini | `cached_network_image` |
| Dati locali | `shared_preferences` (tenant attivo, cache della configurazione) |
| Lingue | `intl` e localizzazioni di `material_ui` (file `.arb`) |

### Pattern architetturale: MVVM + Repository

È il pattern raccomandato dalla documentazione ufficiale di Flutter. Flutter è
**reattivo**: la View si ridisegna da sola quando cambia lo stato che osserva.
Per questo al posto del Controller di MVC c'è un **ViewModel**, che contiene lo
stato della schermata e le azioni possibili.

| Componente | File | Equivalente Java / Spring MVC | Responsabilità |
|---|---|---|---|
| **View** | `xxx_screen.dart`, `widgets/` | JSP / Thymeleaf | Disegna la UI dallo stato; nessuna logica |
| **ViewModel** | `xxx_view_model.dart` | `@Controller` con stato | Stato della schermata (caricamento / dati / errore) e azioni |
| **Repository** | `data/repositories/` | `@Repository` / DAO | Unico punto di accesso a un tipo di dato |
| **Service** | `data/services/` | Client esterno (RestTemplate, Feign) | Chiamate HTTP a microservizio e backend, Firebase, storage locale |
| **Model** | `data/models/` | POJO / `record` + Lombok `@Value` | Dati immutabili (`freezed`) |
| **Provider** | accanto a ogni classe | Bean + `@Autowired` | Dependency injection con Riverpod |

```mermaid
flowchart LR
  V[View] -- azioni --> VM[ViewModel]
  VM -- stato --> V
  VM --> R[Repository]
  R --> S[Service]
  S --> SB[(Microservizio<br/>e backend)]
```

**Regole:**
- La View parla **solo** con il proprio ViewModel. Non chiama mai repository o servizi.
- Il ViewModel non importa widget Flutter e non conosce HTTP: usa i repository.
- I repository restituiscono **Model**, mai JSON grezzo.
- Uno strato `domain/` (use case) si aggiungerà solo se la logica tra più repository crescerà.

### Struttura delle cartelle: separate per ruolo

Le cartelle dell'**interfaccia** sono separate per area/ruolo. Lo **strato dati**
è invece **condiviso**: un prodotto è lo stesso per cliente e commerciante, e i
permessi li applica il backend in base al ruolo nel token.

```
app/lib/
├── main.dart
├── app/                      # avvio, router (go_router), tema dinamico
├── core/                     # errori, lingue (.arb), widget comuni, utility
│
├── data/                     # STRATO DATI, condiviso da tutti i ruoli
│   ├── models/               # Tenant, Product, Category, Promotion…
│   ├── services/             # ApiClient (HTTP), PushService, LocalStorageService
│   └── repositories/         # TenantRepository, ProductRepository…
│
└── features/                 # STRATO UI, una cartella per area/ruolo
    ├── onboarding/           # COMUNE: chi non è ancora dentro un negozio
    │   ├── welcome/
    │   ├── login/
    │   ├── scan_qr/
    │   └── select_tenant/
    │
    ├── customer/             # AREA CLIENTE
    │   ├── shell/            # menu in basso del cliente
    │   ├── catalog/
    │   ├── promotions/
    │   └── profile/
    │
    └── merchant/             # AREA COMMERCIANTE (titolare + commessi)
        ├── shell/            # menu in basso del commerciante
        ├── catalog/
        ├── promotions/
        ├── profile/
        └── owner/            # SOLO TITOLARE (bloccato dal router per lo staff)
            ├── store_settings/
            └── staff/
```

Ogni cartella di schermata ha la stessa forma:

```
features/customer/catalog/
├── catalog_screen.dart        # View
├── catalog_view_model.dart    # ViewModel
└── widgets/                   # widget usati solo da questa schermata
```

Titolare e commessi condividono `merchant/` perché hanno quasi tutte le schermate
in comune; quelle riservate al titolare stanno in `merchant/owner/`.

`app/` contiene anche `session.dart` (negozio attivo e ruolo, osservati da router
e tema) e `routes.dart` (tutti i percorsi come costanti).

### Repository: interfaccia + implementazione

Ogni repository è un'interfaccia (`abstract interface class`, come in Java) con
un provider che sceglie l'implementazione:

| Interfaccia | Dati finti | Server veri |
|---|---|---|
| `TenantRepository` | `FakeTenantRepository` | `HttpTenantRepository`: `POST /api/auth/guest` (microservizio) |
| `AuthRepository` | `FakeAuthRepository` | `HttpAuthRepository`: `POST /api/auth/login` (microservizio) |
| `ProductRepository` | `FakeProductRepository` | `HttpProductRepository`: `GET /api/products`, `/api/manage/products` (backend del negozio) |

Il provider sceglie in base a `AUTH_URL`, passato in compilazione con
`--dart-define` (≈ `@ConditionalOnProperty`): vuoto → dati finti
(`data/services/fake_backend.dart`), valorizzato → server veri. ViewModel e View
non cambiano.

- `data/services/api_client.dart`: client JSON comune (token `Bearer`, rete assente → `NetworkException`).
- Il login restituisce un `SignedIn` (negozio, ruolo, token); la `Session` lo salva cifrato con `flutter_secure_storage` (Keystore/Keychain) e all'avvio (`main.dart`) lo recupera: l'app si apre direttamente nel negozio.
- **Accesso automatico (D29):** prima di ogni chiamata al backend `SessionController.validAccessToken()` rinnova il token scaduto — il cliente con il codice adesione, il commerciante con il gettone di rinnovo. Dopo 30 giorni, o se il portale ha revocato l'accesso, il commerciante va al login con email e negozio già pronti (`reauthProvider`).
- **Swipe tra le schede:** le schede del menu in basso stanno in un `PageView` (`core/widgets/swipe_branches.dart`, usato come `navigatorContainerBuilder` di go_router); si vedono solo quelle del proprio ruolo e dei moduli attivi.
- Il backend di ogni negozio è `api_base_url` ricevuto dal microservizio. Per le prove su telefono `BACKEND_URL` lo sostituisce (i negozi demo indicano `10.0.2.2`, l'indirizzo del PC visto dall'emulatore).
- Chi lavora in più negozi (`multi@demo.it`) riceve l'elenco nella schermata di login, sceglie e il login si ripete con `tenant_slug`.
- Android: `http://` è permesso solo nella versione di debug (`src/debug/AndroidManifest.xml`); la release accetta solo `https`.

### Navigazione e ruoli

`go_router` decide la schermata con una funzione `redirect`:

| Situazione | Destinazione |
|---|---|
| Nessuna sessione | `/welcome`: "Inserisci codice / Scansiona QR" oppure "Sono un commerciante" |
| Sessione senza tenant attivo | `/tenants`: scelta del negozio (o join se non ce ne sono) |
| Ruolo `customer` | `/shop/...`: vetrina e promozioni |
| Ruolo `owner` / `staff` | `/manage/...`: gestione, con pulsante "Anteprima cliente" verso `/shop/...` |

### Tema dinamico

La configurazione del tenant diventa il tema dell'app:

```dart
ThemeData buildTheme(TenantConfig config, Brightness brightness) {
  return ThemeData(
    useMaterial3: true,
    colorScheme: ColorScheme.fromSeed(
      seedColor: config.primaryColor,
      brightness: brightness,
    ),
  );
}
```

All'avvio si usa la configurazione salvata sul dispositivo, che viene aggiornata
dalla rete in background (requisito R8).

### Contenuti in due lingue

I campi di testo dei contenuti sono salvati come JSON `{"it": "...", "en": "..."}`.
Un'unica funzione sceglie la lingua del telefono, con fallback sull'italiano:

```dart
String localized(Map<String, String> value, Locale locale) =>
    value[locale.languageCode] ?? value['it'] ?? '';
```

## Ambienti

| Ambiente | Uso |
|---|---|
| `dev` | Tutto sul PC: Postgres in Docker, microservizio e backend in modalità sviluppo, dati demo caricati in automatico |
| `prod` | Server reale: segreti (chiavi JWT, chiave di cifratura, password del catalogo) solo in variabili d'ambiente |

Nell'app si sceglie l'indirizzo del microservizio in fase di build con
`--dart-define` (dall'emulatore Android il PC si raggiunge su `10.0.2.2`).
L'indirizzo del backend invece arriva dal microservizio (`apiBaseUrl`).
L'app non contiene **nessuna** chiave segreta.
