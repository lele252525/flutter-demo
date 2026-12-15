# 6. Registro delle decisioni

Ogni decisione importante è registrata qui con data, alternative e motivazione.
Se una decisione cambia, non si cancella: se ne aggiunge una nuova che la sostituisce.

| # | Data | Decisione | Alternative scartate | Motivazione |
|---|---|---|---|---|
| D1 | 2026-12-15 | Framework **Flutter** | React Native | Obiettivo di crescita personale; un solo codice per Android e iOS con UI identica, ideale per un marchio personalizzato |
| D2 | 2026-12-15 | **Una sola app con ruoli** (owner, staff, customer) | Due app separate; app commerciante + web app per i clienti | Un solo codice e una sola pubblicazione; il commerciante vede anche l'esperienza dei clienti |
| D3 | 2026-12-15 | **Una sola app multitenant negli store** | Un'app white-label per negozio | Nessun account sviluppatore per ogni negozio (linea guida Apple 4.2.6); i nuovi negozi non richiedono pubblicazioni. Il white-label resta un'opzione futura. |
| D4 | 2026-12-15 | Backend **Supabase** + **Firebase Cloud Messaging** solo per le push. ⚠️ *Supabase sostituito da D16–D18; Firebase resta per le push* | Firebase completo; backend custom | Postgres con RLS è adatto all'isolamento tra negozi; meno codice server da scrivere |
| D5 | 2026-12-15 | Isolamento con **database condiviso + `tenant_id` + RLS**. ⚠️ *Sostituita da D19* | Uno schema o un database per negozio | Semplice ed economico per il volume previsto |
| D6 | 2026-12-15 | Contenuti gestiti **dall'app**; integrazione con il **gestionale del negozio** se esiste, altrimenti **pannello web React** | Solo app; Flutter Web per il pannello | Non costringere il negozio a reinserire i dati; React è una tecnologia già conosciuta |
| D7 | 2026-12-15 | Primo target: **negozi al dettaglio** | Ristorazione; servizi su appuntamento | Catalogo e promozioni sono subito utili e facili da mostrare |
| D8 | 2026-12-15 | Moduli MVP: **catalogo** e **promozioni con push** | Fedeltà e info negozio nell'MVP | Perimetro ridotto per arrivare prima al pilota |
| D9 | 2026-12-15 | Accesso staff con **email e password** individuali | Account unico del negozio; PIN | Tracciabilità di chi fa cosa |
| D10 | 2026-12-15 | Cliente **ospite**, registrazione facoltativa, join con **QR** o **codice negozio** | Registrazione obbligatoria; ricerca dei negozi | Meno attrito al primo accesso; niente effetto "marketplace" |
| D11 | 2026-12-15 | Piattaforme **Android + iOS** da subito | Solo Android all'inizio | I clienti dei negozi usano entrambe |
| D12 | 2026-12-15 | Lingue **italiano + inglese**, anche per i contenuti, con fallback sull'italiano | Solo italiano | Utile nelle zone turistiche; l'inglese resta facoltativo per non appesantire il commerciante |
| D13 | 2026-12-15 | **Mappa delle schermate e navigazione** come in [07-schermate-e-navigazione.md](07-schermate-e-navigazione.md): Benvenuto, Area cliente, Area commerciante con anteprima cliente | — | Rispecchia i ruoli e i moduli decisi; un'unica app con due aree |
| D14 | 2026-12-15 | **Niente percorso di studio separato**: si impara costruendo l'app, con il codice scritto insieme e spiegato | Esercizi Dart in `studio_dart/` | Preferenza dello sviluppatore: imparare su un caso concreto |
| D15 | 2026-12-15 | Pattern **MVVM + Repository** (raccomandato da Flutter) con Riverpod; cartelle UI **separate per ruolo** (`onboarding/`, `customer/`, `merchant/`, `merchant/owner/`) e strato dati condiviso | MVC; Clean Architecture completa; BLoC | Vicino a MVC (già noto), adatto a una UI reattiva; meno codice ripetitivo di BLoC e Clean; i permessi stanno nel database, quindi i dati non vanno duplicati per ruolo |
| D16 | 2026-12-15 | **Microservizio di autenticazione e indirizzamento** in Java 21 + **Quarkus** (solo per questo servizio): codice negozio, login, token JWT, indirizzo del database del negozio | Supabase Auth; autenticazione dentro il backend | Backend Java già conosciuto; un punto unico che sa "chi sei e dove sono i tuoi dati"; Quarkus è leggero e parte in fretta |
| D17 | 2026-12-15 | **Backend di business** in Java 21 + **Spring Boot 4**, **uno solo multi-tenant** e scalabile orizzontalmente; copia dedicata solo per un negozio molto grande, tramite `api_base_url` | Un backend per ogni negozio | Un solo servizio da aggiornare e monitorare; senza stato in memoria si scala aggiungendo copie |
| D18 | 2026-12-15 | L'app parla **solo** con microservizio e backend; token **JWT RS256** verificati con la chiave pubblica (JWKS) | App collegata ai database; chiave condivisa HS256 | Nessuna credenziale nell'app; il backend verifica i token senza conoscere la chiave privata |
| D19 | 2026-12-15 | **Un database per negozio sullo stesso server Postgres**, più il database `auth_catalog`; server dedicato solo per negozi molto grandi | Database unico con `tenant_id`; un server per negozio | Isolamento forte con utenti Postgres separati, backup per negozio, costi contenuti |
| D20 | 2026-12-15 | Catalogo su **PostgreSQL** | MariaDB | Un solo motore di database da gestire per tutto il sistema |
| D21 | 2026-12-15 | Repository divisa in **cartelle per responsabilità**: `app/`, `microservizio/`, `backend/`, `database/`, `docs/` | Progetti in repository separate | Tutto il sistema in un posto solo, ogni parte con un compito chiaro |
| D22 | 2026-12-15 | Backend con **JdbcClient** (SQL esplicito) e un `DataSource` che smista verso il database del negozio | JPA/Hibernate con multi-tenancy | Hibernate all'avvio richiede un database; SQL esplicito più semplice da seguire |
| D23 | 2026-12-15 | JSON in **snake_case** in microservizio e backend | camelCase | È il formato già usato dai modelli Flutter (`field_rename: snake`) |
| D24 | 2026-12-15 | Sviluppo locale con **docker-compose**: Postgres sulla porta **5433**; microservizio **8081**, backend **8082** | Porte standard 5432/8080 | Sul PC di sviluppo 5432 e 8080 sono già occupate |
| D25 | 2026-12-15 | **Portale di amministrazione** dentro il microservizio, pagine generate dal server con **Qute** (MVC classico) | Pannello separato in React/Angular | Nessun progetto in più da mantenere; stessa base dati del catalogo; funziona anche senza JavaScript |
| D26 | 2026-12-15 | Accesso al portale con **modulo + cookie di sessione cifrato**, amministratori in una tabella a parte (`platform_admin`), protezione **CSRF** su ogni modulo | Stesse credenziali dei commercianti; token JWT nel browser | Chi gestisce la piattaforma non è un commerciante; il cookie `HttpOnly` non è leggibile da JavaScript |
| D27 | 2026-12-15 | Il portale **crea in automatico** database e utente Postgres di un nuovo negozio (password casuale, salvata cifrata) | Creazione a mano con SQL | Un negozio nuovo è pronto in un clic; in produzione si attiva solo se si configura un utente con `CREATEDB` e `CREATEROLE` |
| D28 | 2026-12-15 | **Registro delle attività** (`audit_event`) per ogni modifica fatta dal portale, senza mai salvare password | Nessun registro | Si sa sempre chi ha cambiato cosa e quando |
