// =============================================================
// LEZIONE 6 — Mini progetto: il "motore" della tua app multitenant
// =============================================================
// Simuliamo in console quello che farà l'app vera:
//   1. il cliente inserisce il codice del negozio
//   2. l'app scarica la configurazione (async)
//   3. converte il JSON in classi
//   4. costruisce la home in base ai moduli attivi e alla lingua
//
// Completa i 4 TODO nell'ordine, usando quello che hai visto nelle
// lezioni 1–5. Quando sono tutti ✅, la "SIMULAZIONE APP" in fondo
// mostra due negozi diversi generati dallo stesso codice: è
// esattamente l'idea della tua app multitenant.
//
// Esegui su https://dartpad.dev oppure:
//   dart run studio_dart/06_mini_progetto.dart
// =============================================================

// Finto database (nel progetto vero: Supabase). NON modificarlo.
final Map<String, Map<String, dynamic>> database = {
  'OTTICAROSSI': {
    'nome': 'Ottica Rossi',
    'colore': '#1E5AA8',
    'moduli': ['catalog', 'promotions'],
    'prodotti': [
      {
        'nome': {'it': 'Occhiali da sole', 'en': 'Sunglasses'},
        'prezzo': 89,
        'disponibile': true,
      },
      {
        'nome': {'it': 'Lenti a contatto'}, // manca l'inglese!
        'prezzo': 25.5,
        'disponibile': true,
      },
      {
        'nome': {'it': 'Montatura in titanio', 'en': 'Titanium frame'},
        'prezzo': 149,
        'disponibile': false,
      },
    ],
  },
  'BOUTIQUEANNA': {
    'nome': 'Boutique Anna',
    'colore': '#B83280',
    'moduli': ['catalog'],
    'prodotti': [
      {
        'nome': {'it': 'Borsa in pelle', 'en': 'Leather bag'},
        'prezzo': 120,
        'disponibile': true,
      },
      {
        'nome': {'it': 'Foulard di seta'},
        'prezzo': 45,
        'disponibile': true,
      },
    ],
  },
};

class Prodotto {
  final Map<String, String> nome; // es. {'it': 'Occhiali', 'en': 'Glasses'}
  final double prezzo;
  final bool disponibile;

  const Prodotto({
    required this.nome,
    required this.prezzo,
    required this.disponibile,
  });

  // TODO 1: completa fromJson.
  // Suggerimenti:
  //  - nome:   Map<String, String>.from(json['nome'] as Map)
  //  - prezzo: nel JSON può essere int (89) o double (25.5)
  //            → (json['prezzo'] as num).toDouble()
  factory Prodotto.fromJson(Map<String, dynamic> json) {
    throw UnimplementedError();
  }

  // Già pronto: il nome nella lingua richiesta, con fallback sull'italiano
  String nomeIn(String lingua) => nome[lingua] ?? nome['it'] ?? '';
}

class Negozio {
  final String codice;
  final String nome;
  final String colore;
  final List<String> moduli;
  final List<Prodotto> prodotti;

  const Negozio({
    required this.codice,
    required this.nome,
    required this.colore,
    required this.moduli,
    required this.prodotti,
  });

  // TODO 2: completa fromJson. Il codice NON è dentro il json:
  // arriva come parametro separato.
  // Suggerimento per i prodotti:
  //   (json['prodotti'] as List)
  //       .map((p) => Prodotto.fromJson(p as Map<String, dynamic>))
  //       .toList()
  factory Negozio.fromJson(String codice, Map<String, dynamic> json) {
    throw UnimplementedError();
  }
}

class NegozioNonTrovato implements Exception {
  final String codice;
  NegozioNonTrovato(this.codice);

  @override
  String toString() => 'Nessun negozio con codice "$codice"';
}

// TODO 3: simula il download della configurazione.
//  - normalizza il codice: togli gli spazi ai lati e mettilo in
//    maiuscolo (' otticarossi ' deve funzionare come 'OTTICAROSSI')
//  - aspetta 300 millisecondi (Future.delayed)
//  - se il codice non è nel database lancia NegozioNonTrovato
//  - altrimenti restituisci Negozio.fromJson(...)
Future<Negozio> caricaNegozio(String codice) async {
  throw UnimplementedError();
}

// TODO 4: costruisci il testo della home, una riga alla volta, e
// unisci le righe con '\n'.
//  Riga 1: '=== <nome negozio> ==='
//  Riga 2: 'Menu: ' + le voci separate da ' | ':
//          sempre 'Home', poi 'Catalogo' se c'è il modulo 'catalog',
//          poi 'Promo' se c'è 'promotions', sempre 'Profilo' alla fine
//  Poi, SOLO se c'è il modulo 'catalog', una riga per ogni prodotto
//  DISPONIBILE:  '- <nome nella lingua>: <prezzo formattato>'
//  Il prezzo si formatta come nella lezione 1: 89 → '89,00 €'
//
// Esempio (OTTICAROSSI, lingua 'en'):
// === Ottica Rossi ===
// Menu: Home | Catalogo | Promo | Profilo
// - Sunglasses: 89,00 €
// - Lenti a contatto: 25,50 €
String schermataHome(Negozio negozio, String lingua) {
  throw UnimplementedError();
}

// =============================================================
// Da qui in giù: controlli e simulazione. Non serve modificarli.
// =============================================================

Future<void> main() async {
  print('----- VERIFICHE -----');

  verifica('TODO 1 · Prodotto.fromJson', () {
    final p = Prodotto.fromJson({
      'nome': {'it': 'Test', 'en': 'Test EN'},
      'prezzo': 10,
      'disponibile': false,
    });
    return '${p.nomeIn('en')} | ${p.prezzo.toStringAsFixed(2)} | ${p.disponibile}';
  }, 'Test EN | 10.00 | false');

  verifica('TODO 2 · Negozio.fromJson', () {
    final n = Negozio.fromJson('OTTICAROSSI', database['OTTICAROSSI']!);
    return '${n.codice} | ${n.nome} | ${n.moduli} | ${n.prodotti.length} prodotti';
  }, 'OTTICAROSSI | Ottica Rossi | [catalog, promotions] | 3 prodotti');

  await verificaAsync("TODO 3 · caricaNegozio(' otticarossi ')",
      () async => (await caricaNegozio(' otticarossi ')).nome, 'Ottica Rossi');

  await verificaAsync("TODO 3 · caricaNegozio('PIZZERIA')", () async {
    try {
      await caricaNegozio('PIZZERIA');
      return 'nessun errore lanciato';
    } on NegozioNonTrovato {
      return 'NegozioNonTrovato';
    }
  }, 'NegozioNonTrovato');

  const negozioTest = Negozio(
    codice: 'OTTICAROSSI',
    nome: 'Ottica Rossi',
    colore: '#1E5AA8',
    moduli: ['catalog', 'promotions'],
    prodotti: [
      Prodotto(
          nome: {'it': 'Occhiali da sole', 'en': 'Sunglasses'},
          prezzo: 89,
          disponibile: true),
      Prodotto(nome: {'it': 'Lenti a contatto'}, prezzo: 25.5, disponibile: true),
      Prodotto(
          nome: {'it': 'Montatura in titanio', 'en': 'Titanium frame'},
          prezzo: 149,
          disponibile: false),
    ],
  );
  verifica(
    "TODO 4 · schermataHome (lingua 'en')",
    () => schermataHome(negozioTest, 'en'),
    '=== Ottica Rossi ===\n'
        'Menu: Home | Catalogo | Promo | Profilo\n'
        '- Sunglasses: 89,00 €\n'
        '- Lenti a contatto: 25,50 €',
  );

  const negozioSenzaCatalogo = Negozio(
    codice: 'BAR',
    nome: 'Bar Centrale',
    colore: '#000000',
    moduli: ['promotions'],
    prodotti: [
      Prodotto(nome: {'it': 'Caffè'}, prezzo: 1.2, disponibile: true),
    ],
  );
  verifica(
    'TODO 4 · schermataHome (senza catalogo)',
    () => schermataHome(negozioSenzaCatalogo, 'it'),
    '=== Bar Centrale ===\n'
        'Menu: Home | Promo | Profilo',
  );

  print('\n----- SIMULAZIONE APP -----');
  final accessi = [
    ('otticarossi', 'en'),
    ('BOUTIQUEANNA', 'it'),
    ('PIZZERIA', 'it'),
  ];
  for (final (codice, lingua) in accessi) {
    print('\n> Il cliente inserisce il codice "$codice" (lingua: $lingua)');
    try {
      final negozio = await caricaNegozio(codice);
      print('[tema dell\'app: colore ${negozio.colore}]');
      print(schermataHome(negozio, lingua));
    } on NegozioNonTrovato catch (e) {
      print('⚠️ $e');
    } on UnimplementedError {
      print('⬜ completa prima tutti i TODO');
      break;
    }
  }
}

void verifica(String descrizione, Object? Function() calcola, Object? atteso) {
  try {
    final ottenuto = calcola();
    _stampa(descrizione, ottenuto, atteso);
  } on UnimplementedError {
    print('⬜ $descrizione → da completare');
  } catch (e) {
    print('❌ $descrizione → errore: $e');
  }
}

Future<void> verificaAsync(
  String descrizione,
  Future<Object?> Function() calcola,
  Object? atteso,
) async {
  try {
    final ottenuto = await calcola();
    _stampa(descrizione, ottenuto, atteso);
  } on UnimplementedError {
    print('⬜ $descrizione → da completare');
  } catch (e) {
    print('❌ $descrizione → errore: $e');
  }
}

void _stampa(String descrizione, Object? ottenuto, Object? atteso) {
  final ok = ottenuto.toString() == atteso.toString();
  if (ok) {
    print('✅ $descrizione');
  } else {
    print('❌ $descrizione\n--- ottenuto:\n$ottenuto\n--- atteso:\n$atteso');
  }
}
