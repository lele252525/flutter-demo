# 6. Registro delle decisioni

Ogni decisione importante è registrata qui con data, alternative e motivazione.
Se una decisione cambia, non si cancella: se ne aggiunge una nuova che la sostituisce.

| # | Data | Decisione | Alternative scartate | Motivazione |
|---|---|---|---|---|
| D1 | 2026-12-15 | Framework **Flutter** | React Native | Obiettivo di crescita personale; un solo codice per Android e iOS con UI identica, ideale per un marchio personalizzato |
| D2 | 2026-12-15 | **Una sola app con ruoli** (owner, staff, customer) | Due app separate; app commerciante + web app per i clienti | Un solo codice e una sola pubblicazione; il commerciante vede anche l'esperienza dei clienti |
| D3 | 2026-12-15 | **Una sola app multitenant negli store** | Un'app white-label per negozio | Nessun account sviluppatore per ogni negozio (linea guida Apple 4.2.6); i nuovi negozi non richiedono pubblicazioni. Il white-label resta un'opzione futura. |
| D4 | 2026-12-15 | Backend **Supabase** + **Firebase Cloud Messaging** solo per le push | Firebase completo; backend custom | Postgres con RLS è adatto all'isolamento tra negozi; meno codice server da scrivere |
| D5 | 2026-12-15 | Isolamento con **database condiviso + `tenant_id` + RLS** | Uno schema o un database per negozio | Semplice ed economico per il volume previsto |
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
