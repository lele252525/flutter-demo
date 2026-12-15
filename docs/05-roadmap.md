# 5. Roadmap

| Fase | Obiettivo | Risultato |
|---|---|---|
| **0. Studio** | Dart e basi di Flutter | Esercizi in `studio_dart/` completati, codelab Flutter fatto |
| **1. Proof of concept** | Dimostrare la multitenancy | Demo: due codici negozio → due app diverse |
| **2. MVP** | Catalogo e promozioni completi | App usabile da un negozio reale |
| **3. Pilota** | 1–2 commercianti reali | Feedback, correzioni, casi da mostrare |
| **4. Pubblicazione** | App negli store | Prima versione pubblica |
| **5. Crescita** | Fedeltà, info negozio, pannello web, connettori gestionali | Piani di abbonamento a livelli |

## Fase 0 — Preparazione

- [x] Flutter 3.50.3 installato (`C:\Users\utente\develop\flutter`)
- [ ] `flutter doctor` senza errori per Android: Command-line Tools, licenze, emulatore
- ~~Esercizi `studio_dart/`~~: sostituiti dall'imparare costruendo l'app (D14)

## Fase 1 — Proof of concept

**Obiettivo:** un'app che, con il codice `OTTICAROSSI` o `BOUTIQUEANNA`, mostra
due negozi diversi per nome, colore, logo, menu e prodotti.

- [x] Progetto Flutter creato con la struttura MVVM per ruolo di [02-architettura.md](02-architettura.md)
- [x] Navigazione per ruolo con go_router (benvenuto, area cliente, area commerciante, solo titolare)
- [x] Schermata di benvenuto con inserimento del codice negozio *(dati finti)*
- [x] Tema dinamico dalla configurazione del tenant
- [x] Vetrina in sola lettura *(lista prodotti; categorie da fare)*
- [x] Login commerciante e catalogo di gestione minimo *(dati finti)*
- [x] Italiano e inglese per i testi dell'app e per i contenuti
- [x] Test: regole di accesso, repository finti, flusso cliente completo
- [ ] Prova su emulatore o telefono Android
- [x] Repository divisa in cartelle: `app/`, `microservizio/`, `backend/`, `database/`
- [x] Database catalogo (`database/catalogo/`) con migrazioni Flyway
- [x] Microservizio Quarkus: codice negozio, accesso ospite, login, token JWT, JWKS, API interna, dati demo, 19 test su Postgres in Docker
- [x] Database del negozio (`database/negozio/`), dati demo e `docker-compose` con Postgres (porta 5433)
- [x] Backend Spring Boot 4 multi-tenant: verifica JWT, connection pool per negozio, API catalogo, 11 test
- [x] Prova completa: codice negozio → token → prodotti del negozio giusto
- [x] Portale di amministrazione nel microservizio: negozi (con creazione automatica del database), utenti, staff, registro attività; 13 test (32 in tutto)
- [x] Prova completa dal portale: negozio nuovo → titolare → prodotti dal backend → visibili al cliente
- [x] Repository HTTP nell'app (microservizio + backend), scelti con `--dart-define=AUTH_URL`; 11 test con server finto (29 in tutto)
- [x] APK di prova (`flutter build apk --debug`) che parla con i server sul PC

## Fase 2 — MVP

- [ ] Scansione del QR e deep link (`https://<dominio>/s/<CODICE>`)
- [ ] Gestione del catalogo dall'app (CRUD, foto, visibilità)
- [ ] Import dei prodotti da CSV/Excel
- [ ] Promozioni: creazione, elenco, validità
- [ ] Notifiche push (Firebase, inviate dal backend)
- [ ] Inviti allo staff
- [ ] Scelta del negozio per chi ne ha più di uno
- [ ] Anteprima cliente per owner e staff
- [ ] Registrazione facoltativa del cliente ed eliminazione dell'account
- [ ] Contenuti in due lingue con fallback
- [ ] Limite ai tentativi di login e di inserimento codice
- [x] Accesso automatico: codice adesione una volta sola; commercianti 30 giorni poi password (D29)
- [x] Swipe tra le schede del menu in basso

## Da decidere più avanti

- Nome dell'app e dominio, necessari per QR e deep link
- Identificativo definitivo dell'app negli store (oggi provvisorio: `it.appnegozi.app_negozi`)
- Prezzi e piani di abbonamento
- Ordine dei moduli successivi (fedeltà, info negozio)
- Primi gestionali da integrare, in base ai commercianti del pilota
- Mac o servizio di build cloud (es. Codemagic) per compilare la versione iOS
