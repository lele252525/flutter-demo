# 4. Sicurezza e privacy

## Isolamento tra negozi

| Regola | Perché |
|---|---|
| RLS attiva su **ogni** tabella con `tenant_id` | Il filtro lo applica il database, non l'app |
| Il `tenant_id` passato dall'app **non è mai fonte di autorizzazione** | Un client manomesso può mandare qualsiasi valore |
| Le operazioni privilegiate (join, inviti, push, import) passano da funzioni SQL `security definer` o da Edge Functions che **ricontrollano il ruolo** | Un solo punto in cui verificare i permessi |
| Nell'app c'è solo la **anon key** di Supabase; la service role key e le credenziali Firebase stanno solo nelle Edge Functions | Le chiavi segrete non devono mai finire in un'app che chiunque può scaricare e analizzare |
| Test automatici delle policy: "un utente del negozio A non vede i dati del negozio B" | Un errore nelle policy è il rischio più grave di un sistema multitenant |

## Autenticazione

- **Staff e titolari:** email e password (Supabase Auth), con email di conferma e recupero password.
- **Clienti:** sessione **anonima** creata al primo accesso, convertibile in account registrato.
- Il token di sessione è salvato in modo sicuro dal pacchetto `supabase_flutter`.
- Più avanti: limiti al numero di tentativi di join con codice (contro la ricerca a forza bruta dei codici).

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
| Server nell'Unione Europea | Scegliere la regione UE quando si crea il progetto Supabase |
| Consenso alle notifiche | Chiesto dal sistema operativo; spiegarlo prima della richiesta |

## Requisiti degli store

| Store | Requisito |
|---|---|
| Apple | **Eliminazione dell'account** dall'app per chi si è registrato |
| Apple | **Credenziali demo** per il revisore: un negozio demo con un account staff |
| Apple | Linea guida 4.2.6: le app generate da template vanno pubblicate dal titolare dei contenuti. Con **un'unica app multitenant** il problema non si pone. |
| Entrambi | Informativa privacy e dichiarazione dei dati raccolti (App Privacy / Data safety) |
| Entrambi | Account sviluppatore: Apple 99 $/anno, Google 25 $ una tantum |
