import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Stato del carico che si sta preparando (immutabile: ogni modifica crea un nuovo stato).
class ReceiptState {
  const ReceiptState({this.warehouse, this.lines = const [], this.saving = false});

  /// Magazzino scelto; null = il primo della lista (di solito "Negozio").
  final Warehouse? warehouse;

  /// Righe, l'ultima aggiunta in cima.
  final List<ReceiptLine> lines;

  /// true mentre il carico viene registrato.
  final bool saving;

  ReceiptState copyWith({Warehouse? warehouse, List<ReceiptLine>? lines, bool? saving}) => ReceiptState(
        warehouse: warehouse ?? this.warehouse,
        lines: lines ?? this.lines,
        saving: saving ?? this.saving,
      );
}

/// ViewModel del carico merce (≈ un controller con lo stato del modulo).
class ReceiptViewModel extends Notifier<ReceiptState> {
  @override
  ReceiptState build() => const ReceiptState();

  StockRepository get _repository => ref.read(stockRepositoryProvider);

  /// Numero progressivo delle righe (la chiave della riga nello schermo).
  int _nextId = 0;

  void selectWarehouse(Warehouse warehouse) => state = state.copyWith(warehouse: warehouse);

  /// Aggiunge un articolo; se c'è già con la stessa unità (e senza un lotto scelto),
  /// la quantità sale di uno. Un modello non si carica: false, va scelta una variante.
  bool add(ItemDetail item, {String? uom}) {
    if (item.isTemplate) return false;
    final unit = uom ?? item.stockUom;
    final lines = [...state.lines];
    final index = lines.indexWhere(
        (l) => l.itemCode == item.code && l.uom == unit && (l.batchNo ?? '').isEmpty && l.serials.isEmpty);
    if (index >= 0) {
      final line = lines.removeAt(index);
      lines.insert(0, line.copyWith(quantity: line.quantity + 1));
    } else {
      lines.insert(
        0,
        ReceiptLine(
          id: _nextId++,
          itemCode: item.code,
          itemName: item.name,
          uom: unit,
          units: item.units,
          hasBatch: item.hasBatch,
          hasExpiry: item.hasExpiry,
          autoBatch: item.autoBatch,
          hasSerial: item.hasSerial,
          autoSerial: item.autoSerial,
          // con i numeri di serie si parte da zero: ogni numero letto è un pezzo
          quantity: item.hasSerial && !item.autoSerial ? 0 : 1,
        ),
      );
    }
    state = state.copyWith(lines: lines);
    return true;
  }

  /// Codice letto con la fotocamera: l'articolo entra nella confezione del codice
  /// (es. il codice della scatola da 6 aggiunge "1 Conf"). null = codice sconosciuto.
  Future<ItemDetail?> addBarcode(String barcode) async {
    final item = await _repository.itemByBarcode(barcode);
    if (item != null) add(item, uom: item.unitOfBarcode(barcode.trim()));
    return item;
  }

  /// Articolo scelto dalla ricerca. Torna la scheda: se è un modello non è stato
  /// aggiunto e lo schermo fa scegliere la variante.
  Future<ItemDetail> addItemCode(String code) async {
    final item = await _repository.item(code);
    add(item);
    return item;
  }

  /// Quantità della riga [index] che contiene l'articolo appena aggiunto.
  double quantityOf(String itemCode) =>
      state.lines.where((l) => l.itemCode == itemCode).fold(0, (sum, l) => sum + l.quantity);

  void setQuantity(int index, double quantity) => _update(index, (l) => l.copyWith(quantity: quantity));

  /// − e +: parte dalla quantità attuale nello stato (anche con due tocchi rapidi
  /// prima che lo schermo si ridisegni), mai sotto zero.
  void changeQuantity(int index, double delta) => _update(
        index,
        (l) => l.copyWith(quantity: (l.quantity + delta).clamp(0, double.infinity).toDouble()),
      );

  void setUnit(int index, String uom) => _update(index, (l) => l.copyWith(uom: uom));

  void setUnitCost(int index, double? cost) => _update(index, (l) => l.copyWith(unitCost: () => cost));

  void setBatch(int index, String? batch) => _update(index, (l) => l.copyWith(batchNo: () => batch));

  void setExpiry(int index, DateTime? expiry) => _update(index, (l) => l.copyWith(expiryDate: () => expiry));

  /// Numero di serie letto o scritto per la riga [lineId]: false se c'è già (in qualsiasi riga).
  /// La quantità segue il numero dei pezzi.
  bool addSerial(int lineId, String serial) {
    final value = serial.trim();
    if (value.isEmpty || state.lines.any((l) => l.serials.contains(value))) return false;
    final index = state.lines.indexWhere((l) => l.id == lineId);
    if (index < 0) return false;
    _update(index, (l) {
      final serials = [...l.serials, value];
      return l.copyWith(serials: serials, quantity: serials.length.toDouble());
    });
    return true;
  }

  void removeSerial(int lineId, String serial) {
    final index = state.lines.indexWhere((l) => l.id == lineId);
    if (index < 0) return;
    _update(index, (l) {
      final serials = [...l.serials]..remove(serial);
      return l.copyWith(serials: serials, quantity: serials.length.toDouble());
    });
  }

  void remove(int index) => state = state.copyWith(lines: [...state.lines]..removeAt(index));

  void _update(int index, ReceiptLine Function(ReceiptLine) change) {
    final lines = [...state.lines];
    lines[index] = change(lines[index]);
    state = state.copyWith(lines: lines);
  }

  /// Registra e conferma il carico. Le righe a quantità zero non si mandano.
  Future<ReceiptResult> submit({required Warehouse fallbackWarehouse, String? notes}) async {
    state = state.copyWith(saving: true);
    try {
      final result = await _repository.receive(
        warehouse: state.warehouse ?? fallbackWarehouse,
        lines: [for (final l in state.lines) if (l.quantity > 0) l],
        notes: notes,
      );
      refreshStock(ref); // giacenze e schede vanno rilette
      state = ReceiptState(warehouse: state.warehouse);
      return result;
    } finally {
      // se è andato male le righe restano lì, da correggere
      if (ref.mounted) state = state.copyWith(saving: false);
    }
  }
}

final receiptViewModelProvider =
    NotifierProvider.autoDispose<ReceiptViewModel, ReceiptState>(ReceiptViewModel.new);
