// =============================================================
// LEZIONE 4 — Asincronia: Future, async/await, eccezioni, Stream
// =============================================================
// Esegui su https://dartpad.dev oppure:
//   dart run studio_dart/04_async.dart
// ⬜ = da completare   ❌ = sbagliato   ✅ = corretto
// =============================================================

// main può essere async, come una funzione qualsiasi
Future<void> main() async {
  await teoria();
  print('\n----- ESERCIZI -----');
  await esercizi();
}

// Finto database: nel progetto vero sarà Supabase
final Map<String, Map<String, dynamic>> _db = {
  'OTTICAROSSI': {'nome': 'Ottica Rossi', 'colore': '#1E5AA8'},
  'BOUTIQUEANNA': {'nome': 'Boutique Anna', 'colore': '#B83280'},
};

// Eccezione personalizzata: una classe che implementa Exception
class NegozioNonTrovato implements Exception {
  final String codice;
  NegozioNonTrovato(this.codice);

  @override
  String toString() => 'Nessun negozio con codice $codice';
}

// Future<T> = Promise<T>. async / await funzionano come in JS.
Future<Map<String, dynamic>> scaricaConfig(String codice) async {
  await Future.delayed(const Duration(milliseconds: 300)); // simula la rete
  final config = _db[codice];
  if (config == null) throw NegozioNonTrovato(codice);
  return config;
}

// async* + yield = Stream: una sequenza di valori che arrivano nel
// tempo, come un Observable. Supabase Realtime e Firebase usano Stream.
Stream<String> notifichePromo() async* {
  final promo = ['-10% occhiali', '2x1 lenti', 'Saldi!'];
  for (final p in promo) {
    await Future.delayed(const Duration(milliseconds: 200));
    yield p;
  }
}

Future<void> teoria() async {
  print('Carico la configurazione...');
  final config = await scaricaConfig('OTTICAROSSI');
  print('Caricato: ${config['nome']}');

  // try / catch: "on Tipo" cattura solo quel tipo di eccezione
  try {
    await scaricaConfig('NONESISTE');
  } on NegozioNonTrovato catch (e) {
    print('Errore gestito: $e');
  } finally {
    print('(finally viene eseguito sempre)');
  }

  // Future.wait = Promise.all: più richieste in parallelo
  final tutte = await Future.wait([
    scaricaConfig('OTTICAROSSI'),
    scaricaConfig('BOUTIQUEANNA'),
  ]);
  print('Caricati insieme: ${tutte.map((c) => c['nome']).toList()}');

  // Ascoltare uno Stream con "await for"
  await for (final p in notifichePromo()) {
    print('Push ricevuta: $p');
  }

  // In alternativa: .listen(), simile a subscribe()
  // notifichePromo().listen((p) => print(p));
}

// =============================================================
// ESERCIZI
// =============================================================

// 1) Restituisci il nome del negozio usando scaricaConfig.
//    Se il negozio non esiste restituisci 'Negozio sconosciuto'.
//    Suggerimento: try / on NegozioNonTrovato
Future<String> nomeNegozio(String codice) async {
  // TODO
  throw UnimplementedError();
}

// 2) Carica IN PARALLELO tutti i codici e restituisci la lista dei colori.
//    Suggerimento: Future.wait(codici.map(...)) e poi un altro map
Future<List<String>> coloriNegozi(List<String> codici) async {
  // TODO
  throw UnimplementedError();
}

// 3) Crea uno Stream che emette i numeri da "da" fino a 0.
//    Esempio: contoAllaRovescia(3) emette 3, 2, 1, 0
//    Suggerimento: riscrivi la funzione con async* e yield
Stream<int> contoAllaRovescia(int da) => throw UnimplementedError(); // TODO

Future<void> esercizi() async {
  await verificaAsync(
      "nomeNegozio('OTTICAROSSI')", () => nomeNegozio('OTTICAROSSI'), 'Ottica Rossi');
  await verificaAsync(
      "nomeNegozio('PIZZERIA')", () => nomeNegozio('PIZZERIA'), 'Negozio sconosciuto');
  await verificaAsync(
    'coloriNegozi',
    () => coloriNegozi(['OTTICAROSSI', 'BOUTIQUEANNA']),
    ['#1E5AA8', '#B83280'],
  );
  await verificaAsync(
      'contoAllaRovescia(3)', () => contoAllaRovescia(3).toList(), [3, 2, 1, 0]);
}

// Funzione di supporto per i controlli: non serve modificarla.
Future<void> verificaAsync(
  String descrizione,
  Future<Object?> Function() calcola,
  Object? atteso,
) async {
  try {
    final ottenuto = await calcola();
    final ok = ottenuto.toString() == atteso.toString();
    print('${ok ? '✅' : '❌'} $descrizione → $ottenuto'
        '${ok ? '' : '   (atteso: $atteso)'}');
  } on UnimplementedError {
    print('⬜ $descrizione → da completare');
  } catch (e) {
    print('❌ $descrizione → errore: $e');
  }
}
