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

  void selectWarehouse(Warehouse warehouse) => state = state.copyWith(warehouse: warehouse);

  /// Aggiunge un articolo; se c'è già con la stessa unità, la quantità sale di uno.
  void add(ItemDetail item, {String? uom}) {
    final unit = uom ?? item.stockUom;
    final lines = [...state.lines];
    final index = lines.indexWhere((l) => l.itemCode == item.code && l.uom == unit);
    if (index >= 0) {
      final line = lines.removeAt(index);
      lines.insert(0, line.copyWith(quantity: line.quantity + 1));
    } else {
      lines.insert(0, ReceiptLine(itemCode: item.code, itemName: item.name, uom: unit, units: item.units));
    }
    state = state.copyWith(lines: lines);
  }

  /// Codice letto con la fotocamera: l'articolo entra nella confezione del codice
  /// (es. il codice della scatola da 6 aggiunge "1 Conf"). null = codice sconosciuto.
  Future<ItemDetail?> addBarcode(String barcode) async {
    final item = await _repository.itemByBarcode(barcode);
    if (item != null) add(item, uom: item.unitOfBarcode(barcode.trim()));
    return item;
  }

  /// Articolo scelto dalla ricerca.
  Future<void> addItemCode(String code) async => add(await _repository.item(code));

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
