# Regole per Claude in questo progetto

## Lingua: SEMPRE italiano

Tutto ciò che l'utente vede è in italiano, senza eccezioni:

- risposte e **ogni messaggio intermedio**, anche di una riga ("Ora scrivo...", "Verifico...");
- ragionamenti visibili;
- descrizioni dei comandi, voci della lista attività, riepiloghi finali;
- commenti nel codice e messaggi di commit.

Restano in inglese solo nomi tecnici e identificatori del codice.
Prima di inviare un messaggio, rileggilo: se c'è una frase in inglese, riscrivila.

## Altre regole

- Spiegazioni con analogie Java/Spring (l'utente viene da Java MVC).
- APK: si compilano **solo quando l'utente lo chiede**, con `app\tools\build-apk.ps1`,
  e si chiamano `Flutter - v.X.Y.Z.apk`.
- Repository divisa per responsabilità: `app/`, `microservizio/`, `backend/`, `database/`, `docs/`.
