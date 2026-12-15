# Studio Dart — percorso per chi viene da React Native

Obiettivo: in circa **2 settimane** (1–2 ore al giorno) conoscere Dart abbastanza bene
da iniziare la proof of concept Flutter dell'app multitenant.

Gli esercizi usano già i concetti del progetto vero (negozi, prodotti, moduli,
configurazione del tenant), così niente di quello che scrivi è "buttato".

## Come si usano le lezioni

Ogni file `.dart` è **autonomo** e ha due parti:

1. **Teoria** — codice commentato con il paragone TypeScript → Dart. Leggilo ed eseguilo.
2. **Esercizi** — funzioni con `TODO` da completare. In fondo al file ci sono dei controlli automatici:
   - `⬜` = da completare
   - `❌` = risposta sbagliata (ti mostra cosa era atteso)
   - `✅` = corretto

Per eseguirle hai due strade:

- **Subito, senza installare nulla:** apri <https://dartpad.dev>, sostituisci tutto il contenuto di `lib/main.dart` con il file della lezione e premi **Run**. L'output compare nella scheda **Console**.
  - Gli avvisi *"Don't invoke 'print' in production code"* nella scheda Problems si possono ignorare.
  - DartPad esegue Dart **nel browser**, dove i numeri decimali interi si stampano senza `.0` (`80` invece di `80.0`). Sul tuo PC vedrai `80.0`: è normale.
- **Dopo l'installazione di Flutter:** dalla cartella `app-demo` esegui `dart run studio_dart/01_basi.dart`.

Quando hai finito una lezione, chiedimi di **correggerla**: ti dico cosa va bene
e cosa si scrive in modo più "idiomatico" in Dart.

## Programma

| Giorni | Lezione | Argomenti |
|---|---|---|
| 1 | `01_basi.dart` | `var` / `final` / `const`, tipi, stringhe, **null safety** |
| 2–3 | `02_funzioni_collezioni.dart` | Parametri nominati, arrow function, `List` / `Map` / `Set`, `map` / `where` / `fold`, collection `if` / `for` |
| 4–5 | `03_classi.dart` | Classi immutabili, `fromJson` / `toJson`, getter, `copyWith`, enum, campi privati `_` |
| 6–7 | `04_async.dart` | `Future`, `async` / `await`, eccezioni, `Future.wait`, `Stream` |
| 8–9 | `05_dart_moderno.dart` | Record, pattern matching, `switch` expression, **sealed class**, extension, generics |
| 10–12 | `06_mini_progetto.dart` | Mini progetto: il "motore" della tua app multitenant, in console |

Dopo la lezione 6 si passa a Flutter: prima il codelab ufficiale
<https://docs.flutter.dev/get-started/codelab>, poi la proof of concept.

## Installazione di Flutter (in parallelo, durante la settimana 2)

Dart è **incluso** in Flutter: non serve installarlo a parte.

1. Installa **Git for Windows** e **Visual Studio Code**.
2. In VS Code installa l'estensione **Flutter** (installa anche quella di Dart).
3. Apri la palette comandi (`Ctrl+Shift+P`) → **Flutter: New Project**: VS Code ti propone di **scaricare l'SDK**.
4. Installa **Android Studio**: serve per l'SDK Android e l'emulatore.
5. Da un terminale lancia `flutter doctor` e risolvi i punti segnalati.

Guida ufficiale: <https://docs.flutter.dev/get-started/install/windows>

## Cheat sheet TypeScript → Dart

| TypeScript | Dart |
|---|---|
| `let x = 1` | `var x = 1` |
| `const x = 1` | `final x = 1` (`const` in Dart = costante in compilazione) |
| `string \| null` | `String?` |
| `any` | `dynamic` (da evitare) |
| `` `Ciao ${nome}` `` | `'Ciao $nome'` / `'Ciao ${utente.nome}'` |
| `arr.map(f)` | `list.map(f).toList()` ← **serve `.toList()`** |
| `arr.filter(f)` | `list.where(f).toList()` |
| `arr.reduce(f, 0)` | `list.fold(0, f)` |
| `arr.some` / `arr.every` | `list.any` / `list.every` |
| `[...a, ...b]` | `[...a, ...b]` (uguale!) |
| `{ ...obj, x: 1 }` | `obj.copyWith(x: 1)` |
| `obj.campo` (oggetto JSON) | `map['campo']` |
| `Promise<T>` | `Future<T>` |
| `Promise.all([...])` | `Future.wait([...])` |
| Observable / event emitter | `Stream<T>` |
| `function f({a, b}: Props)` | `void f({required int a, int b = 0})` |
| `private x` | `_x` (privato a livello di **file**, non di classe) |
| Discriminated union | `sealed class` + `switch` |
| `interface` | `abstract class` (o qualsiasi classe con `implements`) |
| `export` / `import` | ogni file è una libreria: `import 'file.dart';` |

## Risorse utili

- Dart per sviluppatori JavaScript: <https://dart.dev/resources/coming-from/js-to-dart>
- Tour del linguaggio: <https://dart.dev/language>
- DartPad: <https://dartpad.dev>
