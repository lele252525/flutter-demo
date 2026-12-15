// =============================================================
// LEZIONE 1 — Variabili, tipi, stringhe e null safety
// =============================================================
// Come eseguirla:
//   - senza installare nulla: copia tutto il file su https://dartpad.dev
//     e premi "Run"
//   - con Flutter installato:  dart run studio_dart/01_basi.dart
//
// In fondo trovi gli ESERCIZI: completa le funzioni con "TODO"
// (cancella la riga "throw UnimplementedError();") e riesegui.
// ⬜ = da completare   ❌ = sbagliato   ✅ = corretto
// =============================================================

void main() {
  teoria();
  print('\n----- ESERCIZI -----');
  esercizi();
}

void teoria() {
  // --- VARIABILI ---------------------------------------------
  // TS:  let nome = 'Ottica Rossi';
  var nome = 'Ottica Rossi'; // tipo dedotto: String (e resta String!)
  String citta = 'Milano'; // tipo esplicito
  nome = 'Ottica Bianchi'; // var si può riassegnare...
  // nome = 42;            // ❌ ...ma non con un valore di altro tipo

  // TS:  const codice = 'X';   →   Dart:  final
  final codice = 'OTTICAROSSI';
  // codice = 'ALTRO';     // ❌ final non si può riassegnare

  // In Dart "const" è più forte: il valore deve essere noto già
  // quando il programma viene compilato. In Flutter lo vedrai spesso
  // davanti ai widget, es. const Text('Ciao'), per le performance.
  const iva = 0.22;

  print('Negozio: $nome ($codice) a $citta');

  // --- TIPI BASE ----------------------------------------------
  int pezzi = 3; // numeri interi
  double prezzo = 19.90; // numeri con la virgola
  bool attivo = true;
  // num     = int oppure double
  // dynamic = come "any" in TS: disattiva i controlli. Evitalo.
  print('Attivo: $attivo');

  // --- STRINGHE -----------------------------------------------
  // TS:  `Totale ${x}`   →   Dart:  'Totale $x'  oppure  '${espressione}'
  final totale = prezzo * pezzi * (1 + iva);
  print('Totale: ${totale.toStringAsFixed(2)} €');
  print('Maiuscolo: ${nome.toUpperCase()}');

  // Stringhe su più righe: tre apici
  const multiriga = '''
Riga 1
Riga 2''';
  print(multiriga);

  // --- NULL SAFETY --------------------------------------------
  // Di default NESSUN tipo può contenere null.
  // String?  =  String oppure null      (TS: string | null)
  String? telefono = cercaTelefono('OTTICAROSSI');
  String? fax = cercaTelefono('NEGOZIO_SENZA_TELEFONO');

  print('Fax: ${fax ?? 'non disponibile'}'); // ?? come in TS
  print('Lunghezza fax: ${fax?.length}'); // ?. come in TS → null

  // Dopo un controllo, Dart "promuove" la variabile a non-null:
  if (telefono != null) {
    // qui telefono è String, non String?: niente ?. necessario
    print('Telefono: $telefono (${telefono.length} caratteri)');
  }

  // !  = "fidati, non è null" (come in TS). Se invece è null → crash.
  // Usalo il meno possibile.

  // ??= assegna solo se la variabile è null
  String? valuta;
  valuta ??= 'EUR';
  print('Valuta: $valuta');
}

String? cercaTelefono(String codiceNegozio) {
  if (codiceNegozio == 'OTTICAROSSI') return '02 1234567';
  return null;
}

// =============================================================
// ESERCIZI
// =============================================================

// 1) Restituisci il prezzo in formato italiano: 2 decimali,
//    virgola al posto del punto e simbolo € alla fine.
//    Esempio: 19.9  →  '19,90 €'
//    Suggerimento: toStringAsFixed(2) e replaceAll('.', ',')
String formattaPrezzo(double prezzo) {
  // TODO
  throw UnimplementedError();
}

// 2) Restituisci 'Ciao <nome>!' oppure 'Ciao ospite!' se il nome
//    è null OPPURE vuoto ('').
//    Suggerimento: le stringhe hanno la proprietà .isEmpty
String saluto(String? nomeCliente) {
  // TODO
  throw UnimplementedError();
}

// 3) Applica lo sconto (in percentuale) al prezzo.
//    Se lo sconto è null il prezzo resta uguale.
//    Esempio: prezzoScontato(100, 20) → 80.0
double prezzoScontato(double prezzo, int? sconto) {
  // TODO
  throw UnimplementedError();
}

void esercizi() {
  verifica('formattaPrezzo(19.9)', () => formattaPrezzo(19.9), '19,90 €');
  verifica('formattaPrezzo(5)', () => formattaPrezzo(5), '5,00 €');
  verifica("saluto('Mario')", () => saluto('Mario'), 'Ciao Mario!');
  verifica('saluto(null)', () => saluto(null), 'Ciao ospite!');
  verifica("saluto('')", () => saluto(''), 'Ciao ospite!');
  verifica('prezzoScontato(100, 20)', () => prezzoScontato(100, 20), 80.0);
  verifica('prezzoScontato(50, null)', () => prezzoScontato(50, null), 50.0);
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
