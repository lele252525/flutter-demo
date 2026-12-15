# 7. Schermate e navigazione

Struttura dell'app approvata il 2026-12-15 (decisione D13).

## Mappa delle schermate

```
Avvio (carica sessione e negozio salvato)
│
├── BENVENUTO  (nessun negozio collegato)
│   ├── [Inserisci codice negozio]
│   ├── [Scansiona QR]
│   └── [Sono un commerciante] → Login (email + password)
│
├── SCELTA NEGOZIO  (solo se l'utente appartiene a più negozi)
│
├── AREA CLIENTE  (menu in basso, colori e logo del negozio)
│   ├── Vetrina       → Categorie → Lista prodotti → Dettaglio prodotto
│   ├── Promozioni    → Lista promo → Dettaglio promo
│   └── Profilo       → Lingua, Registrati, Cambia negozio, Elimina account
│
└── AREA COMMERCIANTE  (titolare e commessi)
    ├── Catalogo      → Prodotti, Nuovo/Modifica prodotto, Categorie, Importa CSV
    ├── Promozioni    → Lista, Nuova promo + "Invia notifica"
    ├── Negozio       → Logo e colori, Moduli attivi, QR code da stampare,
    │                   Staff e inviti (solo titolare)
    ├── Profilo
    └── [Anteprima cliente] → apre l'Area cliente così come la vedono i clienti
```

## Flusso all'avvio

```mermaid
flowchart TD
  A[Avvio] --> B{Sessione attiva?}
  B -- no --> W[Benvenuto]
  B -- sì --> C{Quanti negozi?}
  C -- nessuno --> W
  C -- uno --> R{Ruolo nel negozio}
  C -- più di uno --> S[Scelta negozio] --> R
  R -- customer --> CL[Area cliente]
  R -- owner / staff --> CM[Area commerciante]
  CM -- Anteprima cliente --> CL
  W -- codice o QR --> CL
  W -- Sono un commerciante --> L[Login] --> C
```

## Regole

| Regola | Dettaglio |
|---|---|
| Visibilità per ruolo | `customer` vede solo l'Area cliente; `owner` e `staff` vedono l'Area commerciante e possono aprire l'anteprima cliente |
| Funzioni del titolare | Le voci "Staff e inviti" e le impostazioni del negozio sono visibili solo a `owner` |
| Menu dinamico | Le voci del menu in basso dipendono dai moduli attivi del negozio (es. senza `promotions` la voce "Promozioni" non compare) |
| Tema | Colori e logo del negozio si applicano a entrambe le aree |
| Cambio negozio | Dal Profilo; riporta alla Scelta negozio o al Benvenuto |

## Percorsi (go_router)

| Percorso | Schermata |
|---|---|
| `/` | Avvio (decide dove andare) |
| `/welcome` | Benvenuto |
| `/welcome/scan` | Scansione QR |
| `/login` | Login commerciante |
| `/tenants` | Scelta negozio |
| `/shop/catalog`, `/shop/catalog/:categoryId`, `/shop/product/:id` | Vetrina |
| `/shop/promotions`, `/shop/promotions/:id` | Promozioni (cliente) |
| `/shop/profile` | Profilo cliente |
| `/manage/catalog`, `/manage/catalog/product/:id`, `/manage/catalog/import` | Catalogo (gestione) |
| `/manage/promotions`, `/manage/promotions/new` | Promozioni (gestione) |
| `/manage/store`, `/manage/store/staff` | Negozio, staff |
| `/manage/profile` | Profilo commerciante |
| `/s/:code` | Deep link dal QR: collega il negozio e apre la vetrina |

## Perimetro della prima demo (proof of concept)

- Benvenuto con inserimento del codice negozio
- Vetrina: categorie, lista prodotti, dettaglio (sola lettura)
- Login commerciante e catalogo minimo (lista prodotti)
- Tema dinamico dei due negozi demo

Scansione QR, promozioni, push, staff, import e profilo arrivano con l'MVP.
