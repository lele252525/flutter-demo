# 4. Sicurezza e privacy

## Isolamento tra negozi

| Regola | Perché |
|---|---|
| **Un database per negozio**, ognuno con il suo utente Postgres | Il backend, mentre serve il negozio A, non può nemmeno aprire il database del negozio B |
| Il negozio lo decide il **token firmato**, mai un parametro inviato dall'app | Un client manomesso può mandare qualsiasi valore |
| L'app **non si collega mai ai database** e non contiene chiavi segrete | Un'app si può scaricare e analizzare da chiunque |
| Le password dei database dei negozi sono salvate **cifrate** (AES-256-GCM) nel catalogo; la chiave sta solo in una variabile d'ambiente del microservizio | Chi ruba una copia del catalogo non ottiene l'accesso ai negozi |
| L'API interna (`/internal/...`) non è esposta su Internet ed è protetta da una chiave | Solo il backend deve conoscere gli indirizzi dei database |
| Test automatici: "un utente non entra in un negozio dove non lavora", "negozio sospeso non accessibile" | Un errore di isolamento è il rischio più grave di un sistema multitenant |

## Autenticazione

- **Titolari e commessi:** email e password. Le password sono salvate con **bcrypt**. Email inesistente e password sbagliata danno lo **stesso errore** nello stesso tempo, così non si scopre quali email sono registrate.
- **Clienti:** accesso come **ospite** con il solo codice del negozio; registrazione facoltativa più avanti.
- **Token JWT** firmati RS256 dal microservizio: 8 ore per i commercianti, 30 giorni per i clienti. Il backend li verifica con la chiave pubblica (`/.well-known/jwks.json`), senza chiamare il microservizio a ogni richiesta.
- Nell'app l'accesso è salvato con `flutter_secure_storage` (Keychain su iOS, Keystore su Android).
- **Accesso automatico (D29):** il token dei commercianti resta di 8 ore; per non chiedere la password a ogni apertura c'è un gettone di rinnovo casuale (256 bit) valido 30 giorni dal login, che **non si allunga** con l'uso. Nel database c'è solo la sua impronta. Il microservizio lo rifiuta se l'utente è disattivato, non è più nello staff o il negozio è sospeso; il portale lo cancella quando cambia la password. "Esci" lo invalida anche sul server.
- **In produzione:** chiavi RSA, chiave di cifratura, chiave interna e password del catalogo solo in variabili d'ambiente; HTTPS obbligatorio.
- **Portale di amministrazione:** amministratori in una tabella separata; accesso con modulo e cookie di sessione cifrato, `HttpOnly`, `SameSite=Strict`, scadenza dopo 30 minuti di inattività; token CSRF in ogni modulo; le password dei database dei negozi sono cifrate e non vengono mai mostrate né scritte nel registro. In produzione servono `PORTAL_SESSION_KEY` e, per il primo accesso, `PORTAL_ADMIN_EMAIL`/`PORTAL_ADMIN_PASSWORD`.
- **Da fare prima della pubblicazione:** limite ai tentativi di login e di inserimento codice (contro la forza bruta), recupero password.

## GDPR

Lo sviluppatore (la piattaforma) tratta i dati dei clienti **per conto** dei
negozi: il negozio è **titolare** del trattamento, la piattaforma è
**responsabile** del trattamento.

| Cosa serve | Note |
|---|---|
| Contratto di nomina a responsabile del trattamento (DPA) con ogni negozio | Da preparare prima del primo cliente reale |
| Informativa privacy (app e store) | Obbligatoria per la pubblicazione |
| Dati minimi | Il cliente ospite non fornisce dati personali; quello registrato solo l'email |
| Cancellazione dell'account | Dall'app (richiesto anche da Apple) |
| Server nell'Unione Europea | Server e backup dei database in un data center nell'Unione Europea |
| Consenso alle notifiche | Chiesto dal sistema operativo; spiegarlo prima della richiesta |

## Requisiti degli store

| Store | Requisito |
|---|---|
| Apple | **Eliminazione dell'account** dall'app per chi si è registrato |
| Apple | **Credenziali demo** per il revisore: un negozio demo con un account staff |
| Apple | Linea guida 4.2.6: le app generate da template vanno pubblicate dal titolare dei contenuti. Con **un'unica app multitenant** il problema non si pone. |
| Entrambi | Informativa privacy e dichiarazione dei dati raccolti (App Privacy / Data safety) |
| Entrambi | Account sviluppatore: Apple 99 $/anno, Google 25 $ una tantum |
