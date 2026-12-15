// =============================================================
// LEZIONE 2 — Funzioni e collezioni (List, Map, Set)
// =============================================================
// Esegui su https://dartpad.dev oppure:
//   dart run studio_dart/02_funzioni_collezioni.dart
// ⬜ = da completare   ❌ = sbagliato   ✅ = corretto
// =============================================================

void main() {
  teoria();
  print('\n----- ESERCIZI -----');
  esercizi();
}

void teoria() {
  // --- FUNZIONI -----------------------------------------------
  print(somma(2, 3));
  print(doppio(4));

  // Parametri NOMINATI (tra graffe): è come passare un oggetto di
  // props in React, ma senza creare l'oggetto. In Flutter ogni
  // widget li usa: Text('ciao', style: ..., maxLines: 2)
  print(creaEtichetta(nome: 'Occhiali', prezzo: 89));
  print(creaEtichetta(nome: 'Lenti', prezzo: 25, valuta: 'USD'));

  // Parametri posizionali opzionali (tra quadre)
  print(saluta('Anna'));
  print(saluta('Anna', 'Buonasera'));

  // Le funzioni sono valori, come in JS
  final operazione = doppio;
  print(operazione(10));
  // Funzione anonima:  (x) => x * 3   oppure   (x) { return x * 3; }
  final triplo = (int x) => x * 3;
  print(triplo(5));

  // --- LISTE (gli array di JS) --------------------------------
  final categorie = <String>['Occhiali', 'Lenti'];
  categorie.add('Accessori');
  print('${categorie.length} categorie: $categorie');
  print('Prima: ${categorie.first}, ultima: ${categorie.last}');

  // ATTENZIONE: map e where restituiscono un Iterable "pigro",
  // non una List. Serve .toList() (errore classico venendo da JS!)
  final maiuscole = categorie.map((c) => c.toUpperCase()).toList();
  print(maiuscole);

  final prezzi = [89.0, 25.5, 149.0, 12.0];
  final economici = prezzi.where((p) => p < 50).toList(); // = filter
  final totale = prezzi.fold<double>(0, (acc, p) => acc + p); // = reduce
  print('Economici: $economici, totale: $totale');
  print('Almeno uno sopra 100? ${prezzi.any((p) => p > 100)}'); // = some
  print('Tutti positivi? ${prezzi.every((p) => p > 0)}'); // = every

  // Spread e "collection if / for": li userai tantissimo in Flutter
  // per costruire le liste di widget (children: [ ... ]).
  const mostraPromo = true;
  final menu = [
    'Home',
    ...categorie, // spread, come in JS
    if (mostraPromo) 'Promo', // elemento inserito solo se la condizione è vera
    for (final p in economici) 'Offerta ${p.toStringAsFixed(0)} €',
  ];
  print(menu);

  // --- MAP (oggetti / dizionari) ------------------------------
  // In JS useresti un oggetto { }. In Dart, per dati "grezzi" come
  // il JSON si usa Map<String, dynamic>. Per dati strutturati si
  // usano le classi (lezione 3).
  final prodotto = <String, dynamic>{
    'nome': 'Occhiali da sole',
    'prezzo': 89.0,
    'disponibile': true,
  };
  print(prodotto['nome']); // NON prodotto.nome !
  prodotto['prezzo'] = 79.0;
  print('Chiavi: ${prodotto.keys}');
  print('Ha uno sconto? ${prodotto.containsKey('sconto')}');

  // Un valore dynamic va convertito con "as" per usarlo col suo tipo
  final prezzo = prodotto['prezzo'] as double;
  print('Prezzo con IVA: ${(prezzo * 1.22).toStringAsFixed(2)}');

  // --- SET (insieme senza duplicati) --------------------------
  final moduli = {'catalog', 'promotions', 'catalog'};
  print('Moduli: $moduli'); // {catalog, promotions}
}

int somma(int a, int b) {
  return a + b;
}

// Arrow function: per le funzioni fatte di una sola espressione
int doppio(int x) => x * 2;

String creaEtichetta({
  required String nome,
  required double prezzo,
  String valuta = 'EUR', // valore di default
}) =>
    '$nome - $prezzo $valuta';

String saluta(String nome, [String saluto = 'Ciao']) => '$saluto $nome';

// =============================================================
// ESERCIZI
// =============================================================

// Dati di esempio usati dagli esercizi
final List<Map<String, dynamic>> prodottiDemo = [
  {'nome': 'Occhiali da sole', 'prezzo': 89.0, 'disponibile': true},
  {'nome': 'Lenti a contatto', 'prezzo': 25.5, 'disponibile': true},
  {'nome': 'Montatura titanio', 'prezzo': 149.0, 'disponibile': false},
];

// 1) Restituisci i NOMI dei soli prodotti disponibili.
//    Atteso con prodottiDemo: [Occhiali da sole, Lenti a contatto]
//    Suggerimento: where + map + toList, e "as" per i valori dynamic
List<String> nomiDisponibili(List<Map<String, dynamic>> prodotti) {
  // TODO
  throw UnimplementedError();
}

// 2) Calcola il totale del carrello: somma di prezzo * quantita.
//    Ogni riga è tipo {'prezzo': 10.0, 'quantita': 2}
//    Suggerimento: fold<double>(0, (acc, riga) => ...)
double totaleCarrello(List<Map<String, dynamic>> righe) {
  // TODO
  throw UnimplementedError();
}

// 3) Costruisci le voci del menu dell'app usando "collection if":
//    sempre 'Home' come prima voce, poi 'Catalogo' se catalogo è true,
//    poi 'Promo' se promo è true, sempre 'Profilo' come ultima voce.
List<String> vociMenu({required bool catalogo, required bool promo}) {
  // TODO
  throw UnimplementedError();
}

void esercizi() {
  verifica('nomiDisponibili', () => nomiDisponibili(prodottiDemo),
      ['Occhiali da sole', 'Lenti a contatto']);
  verifica(
    'totaleCarrello',
    () => totaleCarrello([
      {'prezzo': 10.0, 'quantita': 2},
      {'prezzo': 5.5, 'quantita': 4},
    ]),
    42.0,
  );
  verifica('totaleCarrello (vuoto)', () => totaleCarrello([]), 0.0);
  verifica('vociMenu(catalogo, no promo)',
      () => vociMenu(catalogo: true, promo: false),
      ['Home', 'Catalogo', 'Profilo']);
  verifica('vociMenu(tutto)', () => vociMenu(catalogo: true, promo: true),
      ['Home', 'Catalogo', 'Promo', 'Profilo']);
  verifica('vociMenu(niente)', () => vociMenu(catalogo: false, promo: false),
      ['Home', 'Profilo']);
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
