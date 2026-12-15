# App multitenant per negozi

Un'unica app mobile (Android e iOS) che ogni negozio al dettaglio può usare come
**"la propria app"**: dopo l'accesso, logo, colori, contenuti e funzioni cambiano in
base al negozio.

- Il **commerciante** e il suo **staff** gestiscono catalogo e promozioni.
- I **clienti** del negozio consultano la vetrina e ricevono le promozioni via notifica push.

> Stato: **proof of concept in corso.** Microservizio, backend e database pronti e
> testati insieme; l'app Flutter usa ancora dati demo in memoria (prossimo passo:
> collegarla alle API vere).

## Struttura della repository

Ogni cartella ha una sola responsabilità:

| Cartella | Responsabilità | Tecnologia | Stato |
|---|---|---|---|
| [`app/`](app/) | App mobile per clienti e commercianti | Flutter 3.50 (Dart) | ✅ collegata ai server (o dati finti), 29 test |
| [`microservizio/`](microservizio/) | Autenticazione, indirizzamento verso il database del negozio e **portale di amministrazione** (`/portale`) | Java 21 + Quarkus 4 | ✅ pronto, 32 test |
| [`backend/`](backend/) | API dei negozi: prodotti, categorie, promozioni | Java 21 + Spring Boot 4 | ✅ pronto, 11 test |
| [`database/`](database/) | Schema SQL di tutti i database (Flyway) | PostgreSQL | ✅ |
| [`docs/`](docs/) | Documentazione del progetto | Markdown | |
| [`studio_dart/`](studio_dart/) | Esercizi Dart iniziali (facoltativi, non più usati) | Dart | |

```
App Flutter ──1. codice / login──► microservizio (Quarkus) ──► auth_catalog
     │                                   ▲
     └──2. API con token JWT──► backend (Spring Boot) ──► tenant_otticarossi, tenant_boutiqueanna, ...
```

## Avviare le singole parti

### App

Requisiti: Flutter 3.50 o superiore (`flutter doctor` senza errori per Android).

```powershell
cd app
flutter pub get
dart run build_runner build   # genera i file *.freezed.dart e *.g.dart
flutter run                   # su emulatore o telefono collegato
flutter test
```

| Per provare | Cosa inserire |
|---|---|
| Area cliente | Codice negozio `OTTICAROSSI` (blu, catalogo + promozioni) oppure `BOUTIQUEANNA` (rosa, solo catalogo) |
| Area commerciante (titolare) | "Sono un commerciante" → `titolare@demo.it`, password di almeno 4 caratteri |
| Area commerciante (commesso) | `staff@demo.it`, password di almeno 4 caratteri |

### Server (microservizio, backend, database)

Requisiti: JDK 21, Docker Desktop avviato.

```powershell
docker compose up -d                     # Postgres (porta 5433)
cd microservizio; .\mvnw.cmd quarkus:dev  # porta 8081, portale su http://localhost:8081/portale (admin@demo.it / demo1234)
cd backend; .\mvnw.cmd spring-boot:run    # porta 8082 (in un altro terminale)
```

Dettagli in [microservizio/README.md](microservizio/README.md),
[backend/README.md](backend/README.md) e [database/README.md](database/README.md).

## Documentazione

1. [Visione e requisiti](docs/01-visione-e-requisiti.md): a cosa serve l'app, chi la usa, cosa c'è nell'MVP
2. [Architettura](docs/02-architettura.md): cartelle, multitenancy, microservizio, flussi, app Flutter
3. [Modello dati](docs/03-modello-dati.md): database catalogo e database dei negozi
4. [Sicurezza e privacy](docs/04-sicurezza-e-privacy.md): isolamento dei negozi, token, GDPR, requisiti degli store
5. [Roadmap](docs/05-roadmap.md): fasi di lavoro e checklist della proof of concept
6. [Registro delle decisioni](docs/06-decisioni.md): cosa è stato deciso, quando e perché
7. [Schermate e navigazione](docs/07-schermate-e-navigazione.md): mappa delle schermate, flusso all'avvio, percorsi

## Stack in breve

| Livello | Tecnologia |
|---|---|
| App | Flutter (Dart), Riverpod, go_router, freezed |
| Autenticazione e indirizzamento | Java 21, Quarkus 4, Hibernate ORM con Panache, SmallRye JWT, Flyway |
| Backend dei negozi | Java 21, Spring Boot 4 (un solo backend multi-tenant) |
| Database | PostgreSQL: `auth_catalog` + un database per negozio sullo stesso server |
| Notifiche push | Firebase Cloud Messaging |
| Pannello web (se il negozio non ha un gestionale) | React |
