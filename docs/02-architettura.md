# 2. Architettura

## Visione d'insieme

```mermaid
flowchart LR
  subgraph Dispositivi
    APP["App Flutter<br/>(Android / iOS)"]
    WEB["Pannello web React<br/>(più avanti)"]
  end
  subgraph Supabase
    AUTH["Auth<br/>(email, ospiti)"]
    DB[("Postgres<br/>+ Row Level Security")]
    ST["Storage<br/>(loghi, foto)"]
    EF["Edge Functions<br/>(push, import CSV, inviti)"]
  end
  FCM["Firebase Cloud<br/>Messaging"]
  GES["Gestionale<br/>del negozio"]

  APP --> AUTH
  APP --> DB
  APP --> ST
  APP --> EF
  WEB --> DB
  EF --> FCM
  FCM -.-> APP
  GES -. "export CSV" .-> EF
```

**Principio guida:** l'app è un'unica "carrozzeria" che si adatta. Tutto ciò che
cambia da negozio a negozio (marchio, moduli, contenuti) sta nel **database**, non
nel codice. Così un nuovo negozio si attiva senza pubblicare l'app.

## Multitenancy

### Strategia: database condiviso + `tenant_id` + Row Level Security

- Tutti i negozi condividono le stesse tabelle.
- Ogni riga di dati ha la colonna `tenant_id`.
- Le **policy RLS** di Postgres fanno vedere a ogni utente solo le righe dei negozi di cui ha una membership.

Il filtro è applicato **dal database**: anche un bug nell'app o una chiamata
manomessa non possono leggere dati di un altro negozio. I dettagli sono in
[03-modello-dati.md](03-modello-dati.md).

### Come l'app sa in quale negozio si trova

1. L'utente ha una sessione Supabase (registrato o ospite) e quindi un `user_id`.
2. Le sue **membership** dicono a quali negozi appartiene e con quale ruolo.
3. L'app tiene in memoria il **tenant attivo** (salvato anche sul dispositivo).
4. Ogni query passa il `tenant_id` attivo **solo come filtro di comodo**: la sicurezza è comunque garantita dalla RLS.

## Flussi principali

### Cliente: primo accesso con QR o codice

```mermaid
sequenceDiagram
  actor C as Cliente
  participant A as App
  participant S as Supabase
  C->>A: Scansiona il QR / inserisce OTTICAROSSI
  A->>S: signInAnonymously() (se non c'è sessione)
  S-->>A: sessione ospite (user_id)
  A->>S: rpc join_tenant('OTTICAROSSI')
  S-->>A: tenant_id + configurazione
  A->>A: applica tema, salva tenant attivo
  A->>A: iscrive il dispositivo al topic push del negozio
  A-->>C: Home del negozio
```

- Il QR contiene un link del tipo `https://<dominio>/s/OTTICAROSSI`. Se l'app è installata lo apre direttamente (App Links su Android, Universal Links su iOS). Altrimenti una pagina web rimanda agli store.
- Il cliente ospite può **registrarsi in seguito**: l'account anonimo viene convertito (stesso `user_id`) e le membership restano.

### Titolare: primo accesso

- **Nella PoC e nell'MVP** il negozio viene creato dal `super_admin`, cioè dallo sviluppatore. Questi genera un invito per il titolare, che si registra con email e password e diventa `owner`.
- In futuro: registrazione self-service del negozio con prova gratuita.

### Invito di un commesso

1. Il titolare inserisce l'email del commesso. Viene creata una riga in `invitations` con un token e una scadenza.
2. Una Edge Function invia l'email con il link d'invito.
3. Il commesso si registra o accede, e la funzione `accept_invitation(token)` crea la sua membership `staff`.

### Invio di una promozione con notifica push

```mermaid
sequenceDiagram
  actor St as Staff
  participant A as App
  participant E as Edge Function send-promo-push
  participant F as Firebase Cloud Messaging
  St->>A: Crea la promo e preme "Pubblica e notifica"
  A->>E: POST { promotion_id } + JWT
  E->>E: verifica che l'utente sia owner/staff del negozio
  E->>F: invia al topic tenant_<id>
  F-->>A: notifica sui telefoni dei clienti
```

Le credenziali Firebase stanno **solo** nella Edge Function, mai nell'app.

### Importazione del catalogo dal gestionale

- **MVP:** il titolare carica un **CSV o Excel** esportato dal gestionale. La Edge Function `import-products` lo valida e aggiorna i prodotti usando il codice articolo (`sku`) come chiave: aggiorna quelli esistenti e crea i nuovi.
- **Più avanti:** connettori dedicati per i gestionali dei clienti reali, con lo stesso schema. Ogni prodotto registra `source` (es. `manual`, `csv`, `<nome gestionale>`) ed `external_id`.
- Se il negozio non ha un gestionale, il catalogo si gestisce dall'app e, più avanti, dal pannello web React.

## L'app Flutter

### Pacchetti principali

| Ambito | Pacchetto |
|---|---|
| Backend | `supabase_flutter` |
| Stato | `flutter_riverpod` (+ `riverpod_annotation`) |
| Navigazione | `go_router` |
| Modelli immutabili e JSON | `freezed`, `json_serializable` |
| Notifiche | `firebase_core`, `firebase_messaging` |
| Scansione QR | `mobile_scanner` |
| Immagini | `cached_network_image` |
| Dati locali | `shared_preferences` (tenant attivo, cache della configurazione) |
| Lingue | `flutter_localizations`, `intl` (file `.arb`) |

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
| **Service** | `data/services/` | Client esterno (RestTemplate, Feign) | Chiamate a Supabase, Firebase, storage locale |
| **Model** | `data/models/` | POJO / `record` + Lombok `@Value` | Dati immutabili (`freezed`) |
| **Provider** | accanto a ogni classe | Bean + `@Autowired` | Dependency injection con Riverpod |

```mermaid
flowchart LR
  V[View] -- azioni --> VM[ViewModel]
  VM -- stato --> V
  VM --> R[Repository]
  R --> S[Service]
  S --> SB[(Supabase)]
```

**Regole:**
- La View parla **solo** con il proprio ViewModel. Non chiama mai repository o servizi.
- Il ViewModel non importa widget Flutter e non conosce Supabase: usa i repository.
- I repository restituiscono **Model**, mai JSON grezzo.
- Uno strato `domain/` (use case) si aggiungerà solo se la logica tra più repository crescerà.

### Struttura delle cartelle: separate per ruolo

Le cartelle dell'**interfaccia** sono separate per area/ruolo. Lo **strato dati**
è invece **condiviso**: un prodotto è lo stesso per cliente e commerciante, e i
permessi li applica il database (RLS).

```
lib/
├── main.dart
├── app/                      # avvio, router (go_router), tema dinamico
├── core/                     # errori, lingue (.arb), widget comuni, utility
│
├── data/                     # STRATO DATI, condiviso da tutti i ruoli
│   ├── models/               # Tenant, Product, Category, Promotion…
│   ├── services/             # SupabaseService, PushService, LocalStorageService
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

| Interfaccia | Oggi (PoC) | Con Supabase |
|---|---|---|
| `TenantRepository` | `FakeTenantRepository` | `SupabaseTenantRepository` |
| `ProductRepository` | `FakeProductRepository` | `SupabaseProductRepository` |
| `AuthRepository` | `FakeAuthRepository` | `SupabaseAuthRepository` |

Le implementazioni finte leggono da `data/services/fake_backend.dart`, che contiene
i due negozi demo in formato JSON snake_case, lo stesso che arriverà dal database.
Passare a Supabase significa cambiare il provider, senza toccare ViewModel e View.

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
| `dev` | Progetto Supabase di sviluppo, dati finti (i due negozi demo) |
| `prod` | Progetto Supabase reale, negozi veri |

L'ambiente si sceglie in fase di build con i **flavors** di Flutter e
`--dart-define`. Nell'app va solo la chiave **pubblica** (anon key) di Supabase.
