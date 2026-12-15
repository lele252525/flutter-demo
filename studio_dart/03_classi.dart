// =============================================================
// LEZIONE 3 — Classi, fromJson/toJson, getter, copyWith, enum
// =============================================================
// Esegui su https://dartpad.dev oppure:
//   dart run studio_dart/03_classi.dart
// ⬜ = da completare   ❌ = sbagliato   ✅ = corretto
// =============================================================

void main() {
  teoria();
  print('\n----- ESERCIZI -----');
  esercizi();
}

// Una classe con campi immutabili (final): è lo stile usato in
// Flutter, dove i dati non si modificano ma si sostituiscono.
class Prodotto {
  final String id;
  final String nome;
  final double prezzo;
  final bool disponibile;

  // Costruttore con parametri nominati. "this.x" assegna il campo.
  const Prodotto({
    required this.id,
    required this.nome,
    required this.prezzo,
    this.disponibile = true,
  });

  // factory = costruttore che può eseguire logica prima di creare
  // l'oggetto. Il pattern fromJson è lo standard in Dart.
  factory Prodotto.fromJson(Map<String, dynamic> json) {
    return Prodotto(
      id: json['id'] as String,
      nome: json['nome'] as String,
      // Nel JSON 89 può arrivare come int: "num" + toDouble() evita crash
      prezzo: (json['prezzo'] as num).toDouble(),
      // Campo opzionale: se manca, vale true
      disponibile: json['disponibile'] as bool? ?? true,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'nome': nome,
        'prezzo': prezzo,
        'disponibile': disponibile,
      };

  // Getter: si legge come un campo (prodotto.prezzoConIva), senza ()
  double get prezzoConIva => prezzo * 1.22;

  // copyWith: i campi sono final, quindi per "modificare" si crea una
  // copia. È l'equivalente di { ...prodotto, prezzo: 10 } in JS.
  Prodotto copyWith({String? nome, double? prezzo, bool? disponibile}) {
    return Prodotto(
      id: id,
      nome: nome ?? this.nome,
      prezzo: prezzo ?? this.prezzo,
      disponibile: disponibile ?? this.disponibile,
    );
  }

  // Come l'oggetto viene stampato con print()
  @override
  String toString() => 'Prodotto($nome, $prezzo €)';
}

// Enum "potenziati": possono avere campi e metodi.
enum Ruolo {
  owner('Titolare'),
  staff('Commesso'),
  customer('Cliente');

  const Ruolo(this.etichetta);
  final String etichetta;

  bool get puoGestire => this == Ruolo.owner || this == Ruolo.staff;
}

class Carrello {
  // L'underscore _ rende privato... ma a livello di FILE, non di
  // classe! Da un altro file .dart _righe non è visibile.
  final List<Prodotto> _righe = [];

  void aggiungi(Prodotto p) => _righe.add(p);
  int get numeroArticoli => _righe.length;
  double get totale => _righe.fold<double>(0, (acc, p) => acc + p.prezzo);
}

void teoria() {
  const occhiali = Prodotto(id: 'p1', nome: 'Occhiali da sole', prezzo: 89);
  print(occhiali);
  print('Con IVA: ${occhiali.prezzoConIva.toStringAsFixed(2)}');

  final scontati = occhiali.copyWith(prezzo: 69);
  print('Originale: $occhiali, copia: $scontati');

  // Il prezzo arriva come int (25): fromJson lo gestisce
  final daJson = Prodotto.fromJson({'id': 'p2', 'nome': 'Lenti', 'prezzo': 25});
  print('Da JSON: $daJson → ${daJson.toJson()}');

  // Enum
  const ruolo = Ruolo.staff;
  print('${ruolo.name} = ${ruolo.etichetta}, può gestire? ${ruolo.puoGestire}');
  // Da stringa (es. letta dal database) a enum:
  print(Ruolo.values.byName('owner').etichetta);

  // Classe con stato privato
  final carrello = Carrello();
  carrello.aggiungi(occhiali);
  carrello.aggiungi(daJson);
  print('Articoli: ${carrello.numeroArticoli}, totale: ${carrello.totale}');

  // Cascade (..): più chiamate sullo stesso oggetto, poi restituisce l'oggetto
  final altro = Carrello()
    ..aggiungi(occhiali)
    ..aggiungi(scontati);
  print('Altro carrello: ${altro.totale}');

  // Uguaglianza: di default == confronta i RIFERIMENTI, come in JS.
  // Nel progetto useremo il pacchetto "freezed" che genera ==,
  // copyWith, fromJson e toJson in automatico.
  final a = Prodotto(id: '1', nome: 'X', prezzo: 1);
  final b = Prodotto(id: '1', nome: 'X', prezzo: 1);
  print('a == b ? ${a == b}');
}

// =============================================================
// ESERCIZI — completa la classe Negozio
// =============================================================

class Negozio {
  final String codice;
  final String nome;
  final String colore; // es. '#1E5AA8'
  final List<String> moduli; // es. ['catalog', 'promotions']

  const Negozio({
    required this.codice,
    required this.nome,
    required this.colore,
    this.moduli = const [],
  });

  // 1) Completa fromJson. Nel JSON "moduli" può mancare: in quel caso
  //    usa una lista vuota.
  //    Suggerimento per la lista:
  //      (json['moduli'] as List?)?.cast<String>() ?? []
  factory Negozio.fromJson(Map<String, dynamic> json) {
    // TODO
    throw UnimplementedError();
  }

  // 2) Getter: true se tra i moduli c'è 'catalog'
  bool get haCatalogo => throw UnimplementedError(); // TODO

  // 3) Restituisci una COPIA del negozio con un nome diverso
  Negozio conNome(String nuovoNome) {
    // TODO
    throw UnimplementedError();
  }

  @override
  String toString() => 'Negozio($codice, $nome, $colore, $moduli)';
}

void esercizi() {
  final json = <String, dynamic>{
    'codice': 'OTTICAROSSI',
    'nome': 'Ottica Rossi',
    'colore': '#1E5AA8',
    'moduli': ['catalog', 'promotions'],
  };
  verifica('Negozio.fromJson', () => Negozio.fromJson(json),
      'Negozio(OTTICAROSSI, Ottica Rossi, #1E5AA8, [catalog, promotions])');
  verifica(
    'Negozio.fromJson senza moduli',
    () => Negozio.fromJson(
        {'codice': 'BOUTIQUE', 'nome': 'Boutique', 'colore': '#000000'}),
    'Negozio(BOUTIQUE, Boutique, #000000, [])',
  );

  const conCatalogo =
      Negozio(codice: 'A', nome: 'A', colore: '#fff', moduli: ['catalog']);
  const senzaCatalogo =
      Negozio(codice: 'B', nome: 'B', colore: '#fff', moduli: ['promotions']);
  verifica('haCatalogo (sì)', () => conCatalogo.haCatalogo, true);
  verifica('haCatalogo (no)', () => senzaCatalogo.haCatalogo, false);

  const vecchio = Negozio(codice: 'C', nome: 'Vecchio nome', colore: '#fff');
  verifica('conNome', () => vecchio.conNome('Nuovo nome'),
      'Negozio(C, Nuovo nome, #fff, [])');
  verifica('conNome non modifica l\'originale', () {
    vecchio.conNome('Nuovo nome');
    return vecchio.nome;
  }, 'Vecchio nome');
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
