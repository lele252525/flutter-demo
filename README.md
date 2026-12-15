# App multitenant per negozi (Flutter)

Un'unica app mobile (Android e iOS) che ogni negozio al dettaglio può usare come
**"la propria app"**: dopo l'accesso, logo, colori, contenuti e funzioni cambiano in
base al negozio.

- Il **commerciante** e il suo **staff** gestiscono catalogo e promozioni.
- I **clienti** del negozio consultano la vetrina e ricevono le promozioni via notifica push.

> Stato: **analisi completata, fase di studio Dart in corso.** Il codice dell'app non è ancora iniziato.

## Contenuto della repository

| Percorso | Cosa contiene |
|---|---|
| [`docs/`](docs/) | Documentazione del progetto: requisiti, architettura, dati, sicurezza, roadmap, decisioni |
| [`studio_dart/`](studio_dart/) | Percorso di studio Dart con esercizi e controlli automatici |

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
