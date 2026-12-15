// =============================================================
// LEZIONE 5 — Dart moderno: record, pattern, sealed class,
//             extension, generics
// =============================================================
// Esegui su https://dartpad.dev oppure:
//   dart run studio_dart/05_dart_moderno.dart
// ⬜ = da completare   ❌ = sbagliato   ✅ = corretto
// =============================================================

void main() {
  teoria();
  print('\n----- ESERCIZI -----');
  esercizi();
}

// --- RECORD: restituire più valori senza creare una classe ----
(double, double) coordinate() => (45.46, 9.19);
({String nome, int punti}) clienteMigliore() => (nome: 'Mario', punti: 120);

// --- SEALED CLASS: le "discriminated union" di TypeScript -----
// TS:  type Stato = { tipo: 'loading' }
//                 | { tipo: 'ok'; prodotti: string[] }
//                 | { tipo: 'errore'; messaggio: string }
sealed class StatoCaricamento {}

class Caricamento extends StatoCaricamento {}

class Caricato extends StatoCaricamento {
  final List<String> prodotti;
  Caricato(this.prodotti);
}

class Errore extends StatoCaricamento {
  final String messaggio;
  Errore(this.messaggio);
}

// --- EXTENSION: aggiungere metodi a tipi che esistono già -----
extension PrezzoEuro on double {
  String get euro => '${toStringAsFixed(2).replaceAll('.', ',')} €';
}

// --- GENERICS: come in TypeScript ----------------------------
class Risposta<T> {
  final T dati;
  final DateTime ricevutaIl;
  Risposta(this.dati) : ricevutaIl = DateTime.now();
}

void teoria() {
  // Record + destructuring (come const [a, b] = ... in JS)
  final (lat, lng) = coordinate();
  print('Negozio a $lat, $lng');
  final (:nome, :punti) = clienteMigliore(); // come const { nome, punti } = ...
  print('$nome ha $punti punti');

  // switch ESPRESSIONE con pattern: restituisce un valore
  for (final puntiCliente in [0, 50, 150]) {
    final livello = switch (puntiCliente) {
      0 => 'Nuovo',
      < 100 => 'Bronzo',
      _ => 'Oro', // _ = qualsiasi altro caso (default)
    };
    print('$puntiCliente punti → $livello');
  }

  // switch su una sealed class: il compilatore ti OBBLIGA a gestire
  // tutti i casi. In Flutter lo userai per caricamento/dati/errore.
  final stati = <StatoCaricamento>[
    Caricamento(),
    Caricato([]),
    Caricato(['Occhiali', 'Lenti']),
    Errore('Connessione assente'),
  ];
  for (final stato in stati) {
    final testo = switch (stato) {
      Caricamento() => '⏳ caricamento',
      Caricato(prodotti: final p) when p.isEmpty => 'Nessun prodotto',
      Caricato(:final prodotti) => '${prodotti.length} prodotti',
      Errore(:final messaggio) => '⚠️ $messaggio',
    };
    print(testo);
  }

  // Extension
  print(89.0.euro);
  print(25.5.euro);

  // Generics
  final r = Risposta<List<String>>(['a', 'b']);
  print('${r.dati.length} elementi ricevuti alle ${r.ricevutaIl.hour}:'
      '${r.ricevutaIl.minute.toString().padLeft(2, '0')}');

  // Pattern su una Map (JSON): controlla le chiavi e i tipi in un colpo solo
  final json = <String, dynamic>{
    'nome': 'Ottica Rossi',
    'moduli': ['catalog'],
  };
  if (json case {'nome': String nomeNegozio, 'moduli': List moduli}) {
    print('$nomeNegozio ha ${moduli.length} moduli');
  }
}

// =============================================================
// ESERCIZI
// =============================================================

// 1) Descrivi lo stato con uno switch expression:
//    Caricamento → 'Caricamento...'
//    Caricato    → 'Trovati N prodotti'   (N = numero di prodotti)
//    Errore      → 'Errore: <messaggio>'
String descriviStato(StatoCaricamento stato) {
  // TODO
  throw UnimplementedError();
}

// 2) Restituisci un record (quanti prezzi ci sono, media dei prezzi).
//    Se la lista è vuota restituisci (0, 0.0).
(int, double) statistiche(List<double> prezzi) {
  // TODO
  throw UnimplementedError();
}

// 3) Completa l'extension: le iniziali delle parole, in maiuscolo.
//    'Ottica Rossi' → 'OR'      'boutique  anna moda' → 'BAM'
//    (attenzione al doppio spazio!)
//    Suggerimento: split(' '), where per scartare le parole vuote,
//    map per prendere la prima lettera, join('')
extension Iniziali on String {
  String get iniziali => throw UnimplementedError(); // TODO
}

void esercizi() {
  verifica('descriviStato(Caricamento)', () => descriviStato(Caricamento()),
      'Caricamento...');
  verifica('descriviStato(Caricato)',
      () => descriviStato(Caricato(['a', 'b', 'c'])), 'Trovati 3 prodotti');
  verifica('descriviStato(Errore)', () => descriviStato(Errore('timeout')),
      'Errore: timeout');
  verifica('statistiche([10, 20, 30])', () => statistiche([10, 20, 30]),
      (3, 20.0));
  verifica('statistiche([])', () => statistiche([]), (0, 0.0));
  verifica("'Ottica Rossi'.iniziali", () => 'Ottica Rossi'.iniziali, 'OR');
  verifica("'boutique  anna moda'.iniziali",
      () => 'boutique  anna moda'.iniziali, 'BAM');
}

// Funzione di supporto per i controlli: non serve modificarla.
void verifica(String descrizione, Object? Function() calcola, Object? atteso) {
  try {
    final ottenuto = calcola();
    final ok = ottenuto.toString() == atteso.toString();
    print('${ok ? '✅' : '❌'} $descrizione → $ottenuto'
        '${ok ? '' : '   (atteso: $atteso)'}');
  } on UnimplementedError {
    print('⬜ $descrizione → da completare');
  } catch (e) {
    print('❌ $descrizione → errore: $e');
  }
}
