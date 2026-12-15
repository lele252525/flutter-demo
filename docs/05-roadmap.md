# 5. Roadmap

| Fase | Obiettivo | Risultato |
|---|---|---|
| **0. Studio** | Dart e basi di Flutter | Esercizi in `studio_dart/` completati, codelab Flutter fatto |
| **1. Proof of concept** | Dimostrare la multitenancy | Demo: due codici negozio → due app diverse |
| **2. MVP** | Catalogo e promozioni completi | App usabile da un negozio reale |
| **3. Pilota** | 1–2 commercianti reali | Feedback, correzioni, casi da mostrare |
| **4. Pubblicazione** | App negli store | Prima versione pubblica |
| **5. Crescita** | Fedeltà, info negozio, pannello web, connettori gestionali | Piani di abbonamento a livelli |

## Fase 0 — Studio

- [ ] Lezioni `studio_dart/01` → `06` completate e corrette
- [ ] Flutter installato, `flutter doctor` senza errori
- [ ] Codelab ufficiale "Your first Flutter app"
- [ ] Basi dei widget: `StatelessWidget` / `StatefulWidget`, layout (`Row`, `Column`, `Expanded`), liste

## Fase 1 — Proof of concept

**Obiettivo:** un'app che, con il codice `OTTICAROSSI` o `BOUTIQUEANNA`, mostra
due negozi diversi per nome, colore, logo, menu e prodotti.

- [ ] Progetto Flutter creato con la struttura delle cartelle di [02-architettura.md](02-architettura.md)
- [ ] Progetto Supabase (regione UE) con le tabelle `tenants`, `memberships`, `categories`, `products`
- [ ] Policy RLS e funzione `join_tenant`
- [ ] Dati demo dei due negozi, con loghi in Storage
- [ ] Schermata di benvenuto con inserimento del codice negozio
- [ ] Sessione ospite e join del negozio
- [ ] Tema dinamico dalla configurazione del tenant
- [ ] Vetrina in sola lettura (categorie e prodotti)
- [ ] Login staff con email e password, area di gestione minima
- [ ] Italiano e inglese per i testi dell'app

## Fase 2 — MVP

- [ ] Scansione del QR e deep link (`https://<dominio>/s/<CODICE>`)
- [ ] Gestione del catalogo dall'app (CRUD, foto, visibilità)
- [ ] Import dei prodotti da CSV/Excel
- [ ] Promozioni: creazione, elenco, validità
- [ ] Notifiche push (Firebase + Edge Function `send-promo-push`)
- [ ] Inviti allo staff
- [ ] Scelta del negozio per chi ne ha più di uno
- [ ] Anteprima cliente per owner e staff
- [ ] Registrazione facoltativa del cliente ed eliminazione dell'account
- [ ] Contenuti in due lingue con fallback
- [ ] Test delle policy RLS

## Da decidere più avanti

- Nome dell'app e dominio, necessari per QR e deep link
- Prezzi e piani di abbonamento
- Ordine dei moduli successivi (fedeltà, info negozio)
- Primi gestionali da integrare, in base ai commercianti del pilota
- Mac o servizio di build cloud (es. Codemagic) per compilare la versione iOS
