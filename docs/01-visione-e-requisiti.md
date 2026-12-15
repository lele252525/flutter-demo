# 1. Visione e requisiti

## Obiettivo

Offrire ai negozi al dettaglio una **propria app mobile** a basso costo, senza
sviluppare un'app diversa per ognuno. Esiste **una sola app**: in base al negozio a
cui l'utente accede, mostra il marchio, i contenuti e le funzioni di quel negozio.

Il primo risultato concreto è una **demo da mostrare ai commercianti**: lo stesso
telefono, con due codici negozio diversi, mostra due app diverse (es. "Ottica
Rossi" in blu, "Boutique Anna" in rosa).

## Glossario

| Termine | Significato |
|---|---|
| **Tenant** | Un negozio cliente della piattaforma. Tutti i dati appartengono a un tenant. |
| **Configurazione del tenant** | Nome, logo, colori, moduli attivi e contatti di un negozio. |
| **Modulo** | Una funzione dell'app attivabile per negozio (catalogo, promozioni, …). |
| **Codice negozio** | Codice breve e leggibile (es. `OTTICAROSSI`) che identifica il tenant. |
| **Membership** | Il legame tra un utente e un tenant, con un ruolo. |

## Utenti e ruoli

Un utente può appartenere a più negozi, con un ruolo diverso in ciascuno.

| Ruolo | Chi è | Cosa può fare |
|---|---|---|
| `owner` | Titolare del negozio | Tutto quello che fa lo staff, più: impostazioni del negozio (logo, colori, contatti), gestione dello staff |
| `staff` | Commesso | Gestire il catalogo, creare promozioni, inviare notifiche |
| `customer` | Cliente del negozio | Vedere la vetrina e le promozioni, ricevere notifiche |
| `super_admin` | Il gestore della piattaforma | Creare e sospendere negozi, assistenza |

**L'app per il commerciante "contiene" l'interfaccia cliente.** Titolare e staff
hanno l'area di gestione e possono passare all'**anteprima cliente** per vedere
esattamente cosa vedono i loro clienti.

## Requisiti funzionali dell'MVP

### Accesso
- **R1** Il cliente si collega a un negozio **scansionando il QR code** esposto nel negozio oppure **inserendo il codice negozio**.
- **R2** Il cliente usa l'app **senza registrarsi** (utente ospite). La registrazione è facoltativa e non fa perdere i dati.
- **R3** Titolare e staff accedono con **email e password**.
- **R4** Il titolare invita i commessi assegnando il ruolo `staff`.
- **R5** Chi appartiene a più negozi sceglie con quale lavorare.

### Personalizzazione
- **R6** Dopo l'accesso l'app applica **nome, logo e colore principale** del negozio.
- **R7** Le sezioni dell'app dipendono dai **moduli attivi** per il negozio.
- **R8** All'avvio l'app mostra subito l'ultima configurazione salvata e poi la aggiorna dalla rete.

### Catalogo / vetrina (modulo `catalog`)
- **R9** Il cliente vede i prodotti disponibili, divisi per categoria, con foto, nome, descrizione e prezzo.
- **R10** Lo staff crea, modifica, nasconde ed elimina prodotti e categorie dall'app.
- **R11** Il titolare può **importare i prodotti da file CSV/Excel** esportato dal proprio gestionale.

### Promozioni (modulo `promotions`)
- **R12** Lo staff crea una promozione con titolo, testo, immagine facoltativa e periodo di validità.
- **R13** Alla pubblicazione si può inviare una **notifica push** a tutti i clienti del negozio.
- **R14** Il cliente vede l'elenco delle promozioni in corso.

### Lingue
- **R15** L'app è in **italiano e inglese** e segue la lingua del telefono.
- **R16** I contenuti del negozio (prodotti, categorie, promozioni) si possono scrivere in entrambe le lingue. **L'inglese è facoltativo**: se manca, si mostra l'italiano.

### Account
- **R17** L'utente registrato può **eliminare il proprio account** dall'app (requisito Apple).

## Requisiti non funzionali

| Requisito | Dettaglio |
|---|---|
| Piattaforme | Android e iOS dallo stesso codice |
| Isolamento | Un negozio non può mai leggere o modificare i dati di un altro (imposto dal database, non solo dall'app) |
| Prestazioni | Home del negozio visibile in meno di 2 secondi con configurazione già salvata |
| Privacy | Conformità al GDPR: dati minimi, informativa, cancellazione su richiesta |
| Manutenibilità | Un nuovo negozio si aggiunge **senza pubblicare una nuova versione** dell'app |

## Fuori dall'MVP (previsti più avanti)

- Carta fedeltà con punti e QR del cliente
- Pagina informazioni negozio (orari, mappa, contatti)
- Pannello web in React per chi non ha un gestionale
- Connettori diretti verso gestionali specifici
- Prenotazioni, ordini e click & collect, pagamenti
- Versione white-label (app dedicata con nome e icona del negozio)
