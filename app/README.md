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

Il telefono deve essere sulla **stessa Wi-Fi** del PC. Al posto di
`192.168.15.66` metti l'indirizzo del PC (`ipconfig`, voce "Indirizzo IPv4"
della scheda Wi-Fi).

```powershell
flutter build apk --debug --dart-define=AUTH_URL=http://192.168.15.66:8081 --dart-define=BACKEND_URL=http://192.168.15.66:8082
```

Il file è `build\app\outputs\flutter-apk\app-debug.apk`: copialo sul telefono
e aprilo (Android chiede di consentire l'installazione da quella fonte).

- Il microservizio deve ascoltare su tutta la rete, non solo sul PC:
  `.\mvnw.cmd quarkus:dev "-Dquarkus.http.host=0.0.0.0"`. Il backend lo fa già.
- La prima volta Windows può chiedere se consentire a Java le connessioni in
  rete: rispondi sì per le **reti private**.
- È una versione di prova: accetta `http://` e pesa circa 160 MB. Quella per gli
  store sarà `flutter build appbundle` con server in `https`.

## Utenti demo

| Accesso | Credenziali |
|---|---|
| Cliente | codice `OTTICAROSSI` o `BOUTIQUEANNA` (o un negozio creato dal portale) |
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
