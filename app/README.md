# app/ — l'app Flutter

Una sola app per clienti, titolari e commessi (MVVM + Repository, Riverpod,
go_router). Architettura in [docs/02-architettura.md](../docs/02-architettura.md#lapp-flutter-app).

## Dati finti o server veri

| Comando | L'app usa |
|---|---|
| `flutter run` | Dati finti in memoria, nessun server |
| `flutter run --dart-define=AUTH_URL=http://10.0.2.2:8081` | Server sul PC, dall'**emulatore** Android |
| vedi sotto | Server sul PC, da un **telefono vero** |

I server si avviano come spiegato nel [README principale](../README.md)
(Postgres con `docker compose up -d`, poi microservizio e backend).

## APK da installare sul telefono

Il telefono deve essere sulla **stessa Wi-Fi** del PC. Si compila con lo script,
che fa tutto da solo:

```powershell
.\tools\build-apk.ps1
```

1. alza la versione in `pubspec.yaml` (`0.0.1` → `0.0.2`, e il numero di build);
2. compila l'APK con gli indirizzi dei server sul PC;
3. lo salva come **`build\app\outputs\flutter-apk\Flutter - v.0.0.2.apk`**.

| Opzione | Quando |
|---|---|
| nessuna | correzioni e piccole novità: sale l'ultima cifra (`0.0.2` → `0.0.3`) |
| `-Parte minor` | funzionalità nuove (`0.0.3` → `0.1.0`) |
| `-Parte major` | versione importante (`0.1.0` → `1.0.0`) |
| `-Ip 192.168.1.20` | se cambia l'indirizzo del PC (`ipconfig`, "Indirizzo IPv4" della Wi-Fi) |

Gli APK vecchi restano nella cartella; attenzione che `flutter clean` cancella
tutta la cartella `build`, APK compresi. Copia l'APK sul telefono e aprilo
(Android chiede di consentire l'installazione da quella fonte).

- Il microservizio deve ascoltare su tutta la rete, non solo sul PC:
  `.\mvnw.cmd quarkus:dev "-Dquarkus.http.host=0.0.0.0"`. Il backend lo fa già.
- La prima volta Windows può chiedere se consentire a Java le connessioni in
  rete: rispondi sì per le **reti private**.
- È una versione di prova: accetta `http://` e pesa circa 160 MB. Quella per gli
  store sarà `flutter build appbundle` con server in `https`.

## Utenti demo

| Accesso | Credenziali |
|---|---|
| Cliente | codice adesione `OTTICAROSSI` o `BOUTIQUEANNA`; per gli altri negozi è nel portale, pagina **Negozi**, colonna "Codice adesione" |
| Titolare | `titolare@demo.it` / `demo1234` |
| Commesso | `staff@demo.it` / `demo1234` |
| Due negozi | `multi@demo.it` / `demo1234`: sceglie il negozio dopo il login |

## Comandi utili

```powershell
flutter analyze
flutter test
dart run build_runner build   # dopo aver cambiato i modelli freezed
flutter gen-l10n              # dopo aver cambiato i testi in lib/core/l10n
```

## Accesso automatico

- **Cliente:** il codice adesione si inserisce una volta; poi l'app si apre sempre nel negozio. "Cambia negozio" nel profilo lo dimentica.
- **Commerciante:** dopo email e password l'app si apre da sola per **30 giorni**; poi chiede di nuovo la password (l'email è già scritta) e riparte per altri 30. "Esci" nel profilo chiude subito l'accesso.
- Il portale toglie l'accesso automatico quando un utente viene disattivato, tolto dallo staff, gli si cambia la password o il negozio viene sospeso.

## Magazzino (titolare e commesso)

La scheda **Magazzino** (subito dopo Catalogo) parla con il gestionale del backend
(`/api/manage/erp`):

- **elenco** con giacenza e prezzo, ricerca per nome, codice o codice a barre, esauriti in rosso;
  filtri **Sottoscorta**, **In scadenza** (con i lotti che scadono a breve) e **Modelli**;
- **lettura del codice a barre** con la fotocamera (pacchetto `mobile_scanner`): apre la scheda dell'articolo;
- **scheda articolo**: giacenza per magazzino con il costo (FIFO/LIFO/medio), previsto e livello di riordino,
  prezzi, codici, lotti con scadenza, numeri di serie, varianti del modello, ultimi movimenti;
- **carico merce**: si leggono i codici uno dopo l'altro (lo stesso codice due volte = quantità +1,
  il codice della scatola aggiunge una confezione), si controllano quantità e costi e si conferma:
  la giacenza cambia subito. Uscendo senza confermare l'app chiede prima.
  Un **modello** fa scegliere la variante; gli articoli **a lotti** chiedono lotto e scadenza
  (o lo creano da soli); quelli **con numeri di serie** si leggono pezzo per pezzo con la fotocamera.

Dal pulsante **Produzione** (in alto nel Magazzino, o dalla scheda di un prodotto con distinta):

- **distinte base** con costo standard al pezzo (materiali, lavorazioni, tempo), componenti, fasi
  e materiali per categoria;
- **Produci**: si scrive la quantità e si vede subito cosa serve e cosa manca; "Produci adesso"
  scarica i componenti e carica il prodotto, "Crea in bozza" impegna soltanto i componenti;
- **ordini di produzione** con i materiali prelevati e il costo effettivo; la bozza si conferma dalla sua scheda.

Configuratore, modifica delle distinte, correzione dei consumi e storno si fanno nel gestionale web.

Dal pulsante **Acquisti** (il camion in alto nel Magazzino):

- **Ordini** ai fornitori con i filtri Da ricevere, In ritardo, Bozze e Tutti; la scheda mostra
  quanto è arrivato riga per riga e la bozza si conferma da lì;
- **Ricevi merce**: le quantità partono da quello che manca; "Arrivato tutto" le riempie,
  "Azzera e conta" le porta a zero per contare con + / − o con lo scanner (ogni lettura aggiunge
  un'unità della riga, una confezione se l'ordine è in confezioni). Si può scrivere il DDT del fornitore;
  gli articoli **a lotti** chiedono lotto e scadenza (senza lotto non si conferma, se non si numerano da soli).
  Confermato, la merce entra subito in magazzino al prezzo dell'ordine;
- **Da ordinare**: gli articoli sotto il livello di riordino con il fornitore abituale e la quantità
  proposta (si tocca per cambiarla); "Crea gli ordini in bozza" fa un ordine per fornitore;
- **Fornitori**: ricerca e scheda con contatti, pagamento, articoli con i prezzi e ordini.

Fatture, pagamenti, resi e anagrafiche si gestiscono nel gestionale web; anche gli articoli con
numeri di serie da scrivere a mano si ricevono da lì (l'app lo segnala sulla riga).

Dal pulsante **Vendite** (la cassa in alto nel Magazzino):

- **Ordini** dei clienti con i filtri Da consegnare, In ritardo, Bozze e Tutti; la scheda mostra
  consegnato e giacenza riga per riga (in rosso se non basta) e la bozza si conferma da lì;
- **Prepara e spedisci**: le quantità partono da quello che manca, fermandosi alla giacenza;
  "Azzera e conta" le porta a zero per prelevare con + / − o con lo scanner. Sotto si sceglie chi
  fa il trasporto (mittente, destinatario o vettore), colli, peso e aspetto dei beni. Confermato,
  il DDT prende il numero e la merce esce dal magazzino (prima i lotti che scadono prima);
- **DDT**: elenco con i filtri Da fatturare, Bozze e Resi, e scheda con trasporto e lotti usciti;
- **Clienti**: ricerca e scheda con condizioni di vendita, ordini e ultimi DDT.

Offerte, fatture, incassi, resi dei clienti e articoli con numeri di serie si gestiscono nel
gestionale web.

Senza server (`flutter run` semplice) usa un magazzino finto in memoria, con una distinta finta
(occhiale da vista = montatura + 2 lenti + montaggio) e due fornitori finti con tre ordini
(uno in ritardo, uno da ricevere, una bozza) che muovono davvero le giacenze finte, e tre clienti
finti con tre ordini (uno in ritardo, uno da consegnare, una bozza) da spedire.

