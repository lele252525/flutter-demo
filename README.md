# App multitenant per negozi (Flutter)

Un'unica app mobile (Android e iOS) che ogni negozio al dettaglio può usare come
**"la propria app"**: dopo l'accesso, logo, colori, contenuti e funzioni cambiano in
base al negozio.

- Il **commerciante** e il suo **staff** gestiscono catalogo e promozioni.
- I **clienti** del negozio consultano la vetrina e ricevono le promozioni via notifica push.

> Stato: **proof of concept in corso.** Struttura MVVM per ruolo pronta, dati demo
> in memoria (Supabase non ancora collegato).

## Avviare l'app

Requisiti: Flutter 3.50 o superiore (`flutter doctor` senza errori per Android).

```powershell
flutter pub get
dart run build_runner build   # genera i file *.freezed.dart e *.g.dart
flutter run                   # su emulatore o telefono collegato
flutter test                  # esegue i test
```

### Dati demo

| Per provare | Cosa inserire |
|---|---|
| Area cliente | Codice negozio `OTTICAROSSI` (blu, catalogo + promozioni) oppure `BOUTIQUEANNA` (rosa, solo catalogo) |
| Area commerciante (titolare) | "Sono un commerciante" → `titolare@demo.it`, password di almeno 4 caratteri |
| Area commerciante (commesso) | `staff@demo.it`, password di almeno 4 caratteri |

## Contenuto della repository

| Percorso | Cosa contiene |
|---|---|
| [`lib/`](lib/) | Codice dell'app (struttura spiegata in [docs/02-architettura.md](docs/02-architettura.md)) |
| [`test/`](test/) | Test automatici |
| [`docs/`](docs/) | Documentazione del progetto: requisiti, architettura, dati, sicurezza, roadmap, decisioni |
| [`studio_dart/`](studio_dart/) | Esercizi Dart iniziali (facoltativi, non più usati) |

## Documentazione

1. [Visione e requisiti](docs/01-visione-e-requisiti.md): a cosa serve l'app, chi la usa, cosa c'è nell'MVP
2. [Architettura](docs/02-architettura.md): multitenancy, flussi principali, stack Flutter e Supabase
3. [Modello dati](docs/03-modello-dati.md): tabelle e regole di accesso (Row Level Security)
4. [Sicurezza e privacy](docs/04-sicurezza-e-privacy.md): isolamento dei negozi, GDPR, requisiti degli store
5. [Roadmap](docs/05-roadmap.md): fasi di lavoro e checklist della proof of concept
6. [Registro delle decisioni](docs/06-decisioni.md): cosa è stato deciso, quando e perché
7. [Schermate e navigazione](docs/07-schermate-e-navigazione.md): mappa delle schermate, flusso all'avvio, percorsi

## Stack in breve

| Livello | Tecnologia |
|---|---|
| App | Flutter (Dart), Riverpod, go_router, freezed |
| Backend | Supabase (Postgres + Row Level Security, Auth, Storage, Edge Functions) |
| Notifiche push | Firebase Cloud Messaging |
| Pannello web (se il negozio non ha un gestionale) | React |
