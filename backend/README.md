# backend/ — API dei negozi

Java 21 + **Spring Boot 4**. **Un solo backend per tutti i negozi**
(multi-tenant), senza stato in memoria: sotto carico si avviano più copie
dietro un bilanciatore.

## Come funziona una richiesta

```
App ──GET /api/products + token──► Spring Security: verifica firma, scadenza, emittente, destinatario
                                       │  (chiave pubblica dal microservizio: /.well-known/jwks.json)
                                       ▼
                               TenantContextFilter: legge tenant_id dal token
                                       │  prima volta? chiede al microservizio dove sta il DB,
                                       │  crea la connection pool e aggiorna lo schema (Flyway)
                                       ▼
                               TenantContext = negozio della richiesta (solo per questo thread)
                                       ▼
                               Controller → CatalogRepository (JdbcClient)
                                       ▼
                               TenantRoutingDataSource → connessione al DB di QUEL negozio
```

Il negozio lo decide **solo il token firmato**: l'app non può chiedere i dati di
un altro negozio, e le query non hanno bisogno di filtri per negozio.

| Pacchetto (`it.appnegozi.shop`) | Contenuto |
|---|---|
| `config/` | `SecurityConfig` (token e ruoli), `DataConfig` (DataSource che smista), `AppProperties` |
| `tenancy/` | Tutto il multi-tenant: contesto, filtro, registro delle pool, client del microservizio |
| `catalog/` | Prodotti, categorie, promozioni: controller, repository, record |
| `web/` | Formato degli errori |

## API

| Endpoint | Ruoli | Cosa fa |
|---|---|---|
| `GET /api/products` | tutti | Prodotti visibili |
| `GET /api/categories` | tutti | Categorie |
| `GET /api/promotions` | tutti | Promozioni valide adesso |
| `GET /api/manage/products` | OWNER, STAFF | Tutti i prodotti, anche nascosti |
| `POST /api/manage/products` | OWNER, STAFF | Crea un prodotto |
| `GET /actuator/health` | pubblico | Stato del servizio |

### Gestionale di magazzino (`/api/manage/erp/...`, OWNER e STAFF)

Logica tradotta da ERPNext (vedi `NOTICE.md`), package `it.appnegozi.shop.erp`.

| Endpoint | Cosa fa |
|---|---|
| `GET/PUT /api/manage/erp/settings` | Impostazioni di magazzino (PUT solo titolare) |
| `GET/POST /api/manage/erp/items`, `GET/PUT/DELETE .../items/{codice}` | Articoli con codici a barre e confezioni |
| `GET /api/manage/erp/items/barcode/{codice}` | Articolo dal codice a barre (per lo scanner) |
| `/api/manage/erp/warehouses`, `item-groups`, `brands`, `uoms` | Anagrafiche |
| `/api/manage/erp/price-lists`, `item-prices` | Listini e prezzi |
| `/api/manage/erp/stock-entries` (`?submit=true`), `.../{n}/submit`, `.../{n}/cancel` | Carichi, scarichi, trasferimenti |
| `/api/manage/erp/stock-reconciliations` | Inventari e giacenza iniziale |
| `GET /api/manage/erp/reports/stock-balance`, `.../stock-ledger` | Giacenze e registro di magazzino |
| `GET /api/manage/erp/items?filter=BELOW_REORDER\|EXPIRING\|TEMPLATES` | Sottoscorta, lotti in scadenza, modelli |
| `/api/manage/erp/batches` (`?expiring=true`), `.../batches/{lotto}` | Lotti con giacenza e scadenza |
| `/api/manage/erp/serial-nos`, `.../serial-nos/{numero}` | Numeri di serie con la loro storia |
| `/api/manage/erp/item-attributes`, `POST .../items/{modello}/variants` | Attributi e creazione delle varianti |
| `GET /api/manage/erp/reports/reorder`, `.../projected-qty`, `.../stock-ageing` | Riordino, disponibilità prevista, anzianità |
| `/api/manage/erp/workstations`, `GET/PUT .../manufacturing-settings` | Centri di lavoro, origine del costo dei materiali |
| `/api/manage/erp/boms`, `.../boms/{n}` (+ `release`, `obsolete`, `new-version`) | Distinte base: bozza, rilascio, versioni |
| `GET .../boms/{n}/explosion`, `summary`, `costs`, `times`, `requirements` | Esplosione, riepilogo, costi per categoria, tempi per reparto, fabbisogni |
| `GET .../boms/{n}/questionnaire`, `configure` | Configuratore (alternative, accessori, parametri, vincoli) |
| `POST .../boms/{n}/produce` | Produzione veloce: ordine creato e confermato insieme |
| `GET .../boms/low-level-codes`, `where-used/{a}`, `implosion/{a}`, `deletion-analysis/{a}`, `duplicates`; `POST .../boms/plan` | Livelli, dove usato, implosione, prima di eliminare, distinte uguali, piano dei fabbisogni |
| `/api/manage/erp/work-orders`, `.../{n}/confirm`, `.../{n}/reverse` | Ordini di produzione (storno solo titolare) |
| `GET/PUT /api/manage/erp/buying-settings` | Tolleranza di sovra-ricevimento e IVA predefinita (PUT solo titolare) |
| `/api/manage/erp/suppliers`, `.../suppliers/{n}/items` | Fornitori e i loro articoli (debito visibile solo al titolare) |
| `.../items/{a}/suppliers`, `PUT .../item-suppliers`, `GET .../items/{a}/purchase-quote`, `purchase-prices` | Fornitori di un articolo, prezzo proposto con la sua origine, prezzi pagati |
| `/api/manage/erp/purchase-orders` (`?status=open\|late\|Draft`), `.../{n}/submit`, `close`, `reopen`, `cancel` | Ordini ai fornitori |
| `GET .../purchase-orders/{n}/receipt-form`, `invoice-form` | Ricevimento e fattura precompilati dall'ordine |
| `/api/manage/erp/purchase-receipts`, `.../{n}/submit`, `cancel`, `return` | Ricevimenti merce e resi al fornitore |
| `/api/manage/erp/purchase-invoices`, `.../{n}/payments`, `DELETE .../supplier-payments/{p}` | Fatture dei fornitori e pagamenti (solo titolare) |
| `GET .../reports/to-receive`, `payables`, `to-bill`, `purchases-by-supplier`, `purchases-by-item` | Da ricevere, scadenzario, da fatturare, analisi (tranne il primo, solo titolare) |
| `GET/POST .../purchase-proposals`, `POST .../purchase-proposals/orders` | Proposte d'ordine dal riordino o dal piano, ordini in bozza per fornitore |
| `GET/PUT /api/manage/erp/company`, `GET/PUT .../selling-settings` | Dati dell'azienda per la fattura elettronica, listino e pagamento proposti, tolleranza sul consegnato (PUT solo titolare) |
| `/api/manage/erp/customers`, `GET .../selling-price` | Clienti (crediti visibili solo al titolare) e prezzo di vendita proposto |
| `/api/manage/erp/quotations`, `.../{n}/status`, `.../{n}/sales-order` | Offerte e passaggio all'ordine |
| `/api/manage/erp/sales-orders` (`?status=to_deliver\|to_bill\|open\|late\|Draft`), `.../{n}/submit`, `close`, `reopen`, `cancel`, `delivery-note`, `invoice` | Ordini dei clienti, DDT o fattura accompagnatoria dall'ordine |
| `/api/manage/erp/delivery-notes` (`?submit=true`), `from-orders`, `.../{n}/submit`, `reopen`, `cancel`, `return` | DDT e resi dei clienti |
| `/api/manage/erp/sales-invoices`, `from-delivery-notes`, `bill-month`, `.../{n}/submit`, `reopen`, `cancel`, `credit-note`, `sent`, `xml`, `payments`; `DELETE .../customer-payments/{p}` | Fatture, differite, note di credito, file FatturaPA e incassi (solo titolare) |
| `GET .../selling/overview`, `to-deliver`, `receivables`, `aging`, `analysis` | Numeri delle vendite, merce da consegnare, crediti, anzianità, analisi con margine |

Annullare un documento confermato è riservato al titolare.

### Gestionale web (`/gestionale`)

Pagine per il commerciante: scrivania, articoli, movimenti (con lettore di codici a barre
USB: scrive il codice e preme Invio), inventari, giacenze (scaricabili per Excel), registro
di magazzino, lotti e scadenze, numeri di serie, riordino, disponibilità, anzianità della merce,
impostazioni (solo titolare, con gli attributi delle varianti). Sezione **Produzione**: distinte
base (elenco per categoria, livelli, distinte uguali; scheda con struttura, esplosione, riepilogo,
costi per categoria, tempi, fabbisogni con "Registra la produzione" e configuratore), ordini di
produzione (consumi effettivi, conferma, storno), piano dei fabbisogni e centri di lavoro. Sezione
**Acquisti**: fornitori (scheda con articoli, prezzi e ordini), ordini ai fornitori (stampabili,
vista per righe), ricevimenti merce e resi, proposte d'ordine (anche dal piano dei fabbisogni) e,
solo per il titolare, fatture fornitori con castelletto IVA e pagamenti, scadenzario e analisi
acquisti. Sezione **Vendite**: clienti, offerte, ordini dei clienti (con la vista della merce da
consegnare riga per riga), DDT stampabili con i dati di trasporto e resi dei clienti e, solo per il
titolare, fatture immediate, differite del mese e note di credito con il file XML per lo SDI,
incassi, crediti per anzianità e analisi vendite; nelle impostazioni i dati dell'azienda e le
condizioni di vendita. Nella scheda articolo: fornitori e prezzi d'acquisto, merce in arrivo, lotti,
seriali, modello con creazione delle varianti, scorte e livelli di riordino, distinte del prodotto,
implosione e "prima di eliminare". Si entra con le
stesse credenziali dell'app.

JSON in `snake_case` (`tenant_id`, `category_id`), come i modelli dell'app.
Errori: `{"code": "...", "message": "...", "fields": {...}}`.

## Comandi

Requisiti: JDK 21, Docker Desktop avviato.

```powershell
docker compose up -d            # dalla cartella principale: Postgres sulla porta 5433
cd backend
.\mvnw.cmd spring-boot:run      # profilo dev, porta 8082 (serve il microservizio su 8081)
.\mvnw.cmd test                 # 129 test con database di negozio in Docker
```

## Produzione

| Variabile | Contenuto |
|---|---|
| `AUTH_SERVICE_URL` | Indirizzo del microservizio (JWKS e API interna) |
| `INTERNAL_API_KEY` | Stessa chiave configurata nel microservizio |

## Da fare

- Rileggere periodicamente l'indirizzo del database (oggi resta in memoria fino al riavvio).
- Chiudere del tutto le pool dei negozi inattivi da molto tempo (oggi restano senza connessioni aperte).
- Modifica ed eliminazione dei prodotti, promozioni, immagini, notifiche push.
- Vendite: il file della fattura elettronica si scarica e si invia a mano (niente canale SDI né
  ricevute di esito); niente ritenuta d'acconto, cassa previdenziale, scissione dei pagamenti o
  sconti a scaglioni; la nota di credito non muove il magazzino (il rientro si fa con il reso dal DDT).
- Acquisti: una fattura con prezzo diverso dal ricevimento non rivaluta il magazzino; il reso esce al
  costo di magazzino; niente importazione FatturaPA, contabilità o note di credito (una riga negativa
  è uno sconto o abbuono); la quantità "richiesta" (`indented_qty`) non è ancora usata.
- Un ricevimento retrodatato ricalcola i movimenti ma non ricalcola i prodotti finiti già prodotti.
