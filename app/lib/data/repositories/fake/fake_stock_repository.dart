import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';

/// Magazzino finto, in memoria: serve senza server (`flutter run` semplice) e nei test.
/// Il costo è un costo medio semplice: il calcolo vero (FIFO, LIFO, …) lo fa il backend.
class FakeStockRepository implements StockRepository {
  FakeStockRepository({this.delay = const Duration(milliseconds: 300), DateTime Function()? now})
      : _now = now ?? DateTime.now;

  final Duration delay;
  final DateTime Function() _now;
  int _counter = 0;

  /// Giorni di preavviso delle scadenze (come nelle impostazioni del gestionale).
  static const expiryWarningDays = 30;

  late final List<_FakeItem> _items = [
    _FakeItem('OCC-SOLE-01', 'Occhiali da sole Aviator', price: 89, cost: 35,
        barcodes: {'8001234567897': 'Pz'}, stock: {'Negozio': 6}),
    _FakeItem('LENTI-GIORN', 'Lenti a contatto giornaliere', price: 25, cost: 11,
        barcodes: {'8000000000017': 'Conf'}, packs: {'Conf': 30}, stock: {'Negozio': 90, 'Magazzino': 300},
        reorderLevel: 120),
    _FakeItem('ASTUCCIO', 'Astuccio rigido', price: 9, cost: 2.5, stock: {}),
    _FakeItem('COLLIRIO', 'Collirio idratante', price: 12, cost: 4,
        barcodes: {'8000000000024': 'Pz'}, stock: {'Negozio': 14}, hasBatch: true, hasExpiry: true,
        batches: {
          'LOT-A1': (warehouse: 'Negozio', qty: 4.0, expiry: _now().add(const Duration(days: 12))),
          'LOT-B2': (warehouse: 'Negozio', qty: 10.0, expiry: _now().add(const Duration(days: 200))),
        }),
    _FakeItem('CUFFIE-BT', 'Cuffie bluetooth', price: 59, cost: 28,
        barcodes: {'8000000000031': 'Pz'}, stock: {'Negozio': 2}, hasSerial: true, serials: {'CB-0001', 'CB-0002'}),
    _FakeItem('MONT', 'Montatura Classic', price: 120, cost: 45, stock: {}, isTemplate: true, attributes: ['Colore']),
    _FakeItem('MONT-NER', 'Montatura Classic - Nero', price: 120, cost: 45,
        barcodes: {'8000000000048': 'Pz'}, stock: {'Negozio': 4}, variantOf: 'MONT', value: 'Nero'),
    _FakeItem('MONT-BLU', 'Montatura Classic - Blu', price: 120, cost: 45, stock: {'Negozio': 1}, variantOf: 'MONT', value: 'Blu'),
    // per la produzione: l'occhiale da vista si monta in negozio (distinta nel finto gestionale)
    _FakeItem('LENTE-ORG', 'Lente organica', price: 30, cost: 12, stock: {'Negozio': 10}),
    _FakeItem('OCC-VISTA', 'Occhiale da vista completo', price: 180, cost: 0, stock: {}),
  ];

  final List<(String, StockMovement)> _movements = [];

  Future<void> _wait() => Future.delayed(delay);

  _FakeItem _find(String code) =>
      _items.where((i) => i.code == code).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  DateTime get _today => DateTime(_now().year, _now().month, _now().day);

  @override
  Future<List<StockItem>> searchItems({String? query, StockFilter filter = StockFilter.all}) async {
    await _wait();
    final q = query?.trim().toLowerCase() ?? '';
    final limit = _today.add(const Duration(days: expiryWarningDays));
    return [
      for (final i in _items)
        if ((q.isEmpty ||
                i.name.toLowerCase().contains(q) ||
                i.code.toLowerCase().contains(q) ||
                i.barcodes.keys.contains(q)) &&
            switch (filter) {
              StockFilter.all => true,
              StockFilter.belowReorder => i.belowReorder,
              StockFilter.expiring => i.nextExpiry != null && !i.nextExpiry!.isAfter(limit),
              StockFilter.templates => i.isTemplate,
            })
          _row(i),
    ];
  }

  @override
  Future<List<BatchStock>> expiringBatches() async {
    await _wait();
    final limit = _today.add(const Duration(days: expiryWarningDays));
    return [
      for (final i in _items)
        for (final b in i.batchStock(_today))
          if (b.expiryDate != null && !b.expiryDate!.isAfter(limit)) b,
    ]..sort((a, b) => a.expiryDate!.compareTo(b.expiryDate!));
  }

  @override
  Future<ItemDetail> item(String code) async {
    await _wait();
    return _detail(_find(code));
  }

  @override
  Future<ItemDetail?> itemByBarcode(String barcode) async {
    await _wait();
    final item = _items.where((i) => i.barcodes.containsKey(barcode.trim())).firstOrNull;
    return item == null ? null : _detail(item);
  }

  @override
  Future<List<StockMovement>> movements(String itemCode, {int limit = 20}) async {
    await _wait();
    return [for (final (code, m) in _movements.reversed) if (code == itemCode) m].take(limit).toList();
  }

  @override
  Future<List<Warehouse>> warehouses() async {
    await _wait();
    return const [Warehouse('Negozio'), Warehouse('Magazzino')];
  }

  /// Stesse regole principali del gestionale: niente modelli, lotto e seriali dove servono.
  @override
  Future<ReceiptResult> receive({
    required Warehouse warehouse,
    required List<ReceiptLine> lines,
    String? notes,
  }) async {
    await _wait();
    if (lines.isEmpty) throw const ValidationException('Aggiungi almeno un articolo');
    for (final (index, line) in lines.indexed) {
      final item = _find(line.itemCode);
      final where = 'Riga ${index + 1}: ';
      if (item.isTemplate) {
        throw ValidationException('$where${item.code} è un modello: scegli una delle sue varianti');
      }
      if (item.hasBatch && (line.batchNo ?? '').trim().isEmpty) {
        throw ValidationException('${where}indica il lotto di ${item.code}');
      }
      if (item.hasSerial) {
        if (line.serials.length != line.quantity) {
          throw ValidationException(
              '${where}hai indicato ${line.serials.length} numeri di serie per ${line.quantity.toInt()} pezzi di ${item.code}');
        }
        final again = line.serials.where(item.serials.contains).firstOrNull;
        if (again != null) throw ValidationException('${where}il numero di serie $again è già in magazzino');
      }
    }
    final number = 'MAT-STE-${_now().year}-${(++_counter).toString().padLeft(5, '0')}';
    var total = 0.0;
    for (final line in lines) {
      final item = _find(line.itemCode);
      final factor = item.packs[line.uom] ?? 1;
      final qty = line.quantity * factor;
      final rate = (line.unitCost ?? item.cost * factor) / factor;
      final before = item.totalQty;
      item.cost = before + qty == 0 ? rate : (before * item.cost + qty * rate) / (before + qty);
      item.stock[warehouse.name] = (item.stock[warehouse.name] ?? 0) + qty;
      if (item.hasBatch) {
        final batch = line.batchNo!.trim();
        final old = item.batches[batch];
        item.batches[batch] = (
          warehouse: warehouse.name,
          qty: (old?.qty ?? 0) + qty,
          expiry: old?.expiry ?? line.expiryDate,
        );
      }
      item.serials.addAll(line.serials);
      total += qty * rate;
      _movements.add((
        item.code,
        StockMovement(
          date: _now(),
          warehouse: warehouse.name,
          quantity: qty,
          balance: item.stock[warehouse.name]!,
          document: number,
          isStocktake: false,
        ),
      ));
    }
    return (number: number, total: total);
  }

  // ---------- usati dal finto gestionale della produzione ----------

  /// Nome di un articolo; errore 404 se non esiste.
  String fakeName(String code) => _find(code).name;

  /// Costo medio attuale di un articolo.
  double fakeCost(String code) => _find(code).cost;

  /// Giacenza in un magazzino (null = tutti).
  double fakeStock(String code, [String? warehouse]) {
    final item = _find(code);
    return warehouse == null ? item.totalQty : item.stock[warehouse] ?? 0;
  }

  /// Il carico di [code] deve indicare il lotto (qui gli articoli a lotti non si numerano da soli).
  bool fakeNeedsBatch(String code) => _find(code).hasBatch;

  /// Movimento di un articolo (niente seriali): [qty] negativa = esce.
  /// In entrata con [rate] il costo medio si ricalcola; con [batchNo] il lotto cresce.
  void fakeMove(String code, String warehouse, double qty,
      {double? rate, required String document, String? batchNo, DateTime? expiry}) {
    final item = _find(code);
    if (batchNo != null && item.hasBatch) {
      final old = item.batches[batchNo];
      item.batches[batchNo] = (warehouse: warehouse, qty: (old?.qty ?? 0) + qty, expiry: old?.expiry ?? expiry);
    }
    if (qty > 0 && rate != null) {
      final before = item.totalQty;
      item.cost = before + qty <= 0 ? rate : (before * item.cost + qty * rate) / (before + qty);
    }
    item.stock[warehouse] = (item.stock[warehouse] ?? 0) + qty;
    _movements.add((
      code,
      StockMovement(
        date: _now(),
        warehouse: warehouse,
        quantity: qty,
        balance: item.stock[warehouse]!,
        document: document,
        isStocktake: false,
      ),
    ));
  }

  /// Numero del prossimo movimento di magazzino.
  String fakeEntryNumber() => 'MAT-STE-${_now().year}-${(++_counter).toString().padLeft(5, '0')}';

  StockItem _row(_FakeItem i) {
    final variants = _items.where((v) => v.variantOf == i.code).toList();
    final qty = i.isTemplate ? variants.fold(0.0, (s, v) => s + v.totalQty) : i.totalQty;
    return StockItem(
      code: i.code,
      name: i.name,
      group: 'Prodotti',
      stockUom: 'Pz',
      quantity: qty,
      stockValue: qty * i.cost,
      price: i.price,
      hasBatch: i.hasBatch,
      hasSerial: i.hasSerial,
      isTemplate: i.isTemplate,
      variantOf: i.variantOf,
      variantCount: variants.length,
      belowReorder: i.belowReorder,
      nextExpiry: i.nextExpiry,
    );
  }

  ItemDetail _detail(_FakeItem i) => ItemDetail(
        code: i.code,
        name: i.name,
        group: 'Prodotti',
        stockUom: 'Pz',
        price: i.price,
        cost: i.cost,
        barcodes: [for (final e in i.barcodes.entries) (code: e.key, uom: e.value)],
        packs: [for (final e in i.packs.entries) (uom: e.key, factor: e.value)],
        stock: [
          for (final e in i.stock.entries)
            WarehouseStock(
              warehouse: e.key,
              quantity: e.value,
              unitCost: i.cost,
              value: e.value * i.cost,
              reorderLevel: e.key == 'Negozio' ? i.reorderLevel : null,
            ),
        ],
        prices: [(priceList: 'Listino vendita', uom: 'Pz', price: i.price, selling: true)],
        hasBatch: i.hasBatch,
        hasExpiry: i.hasExpiry,
        hasSerial: i.hasSerial,
        isTemplate: i.isTemplate,
        variantOf: i.variantOf,
        templateName: i.variantOf == null ? null : _find(i.variantOf!).name,
        attributes: [
          if (i.isTemplate)
            for (final a in i.attributes) (attribute: a, value: null),
          if (i.value != null) (attribute: 'Colore', value: i.value),
        ],
        batches: i.batchStock(_today),
        serialNos: [for (final s in i.serials) (serial: s, warehouse: 'Negozio')],
        variants: [for (final v in _items) if (v.variantOf == i.code) _row(v)],
      );
}

class _FakeItem {
  _FakeItem(this.code, this.name,
      {required this.price,
      required this.cost,
      this.barcodes = const {},
      this.packs = const {},
      required this.stock,
      this.reorderLevel,
      this.hasBatch = false,
      this.hasExpiry = false,
      this.hasSerial = false,
      this.isTemplate = false,
      this.attributes = const [],
      this.variantOf,
      this.value,
      Map<String, ({String warehouse, double qty, DateTime? expiry})>? batches,
      Set<String>? serials})
      : batches = batches ?? {},
        serials = serials ?? {};

  final String code;
  final String name;
  final double price;
  double cost;
  final Map<String, String> barcodes;
  final Map<String, double> packs;
  final Map<String, double> stock;
  final double? reorderLevel;
  final bool hasBatch;
  final bool hasExpiry;
  final bool hasSerial;
  final bool isTemplate;
  final List<String> attributes;
  final String? variantOf;
  final String? value;
  final Map<String, ({String warehouse, double qty, DateTime? expiry})> batches;
  final Set<String> serials;

  double get totalQty => stock.values.fold(0, (a, b) => a + b);

  bool get belowReorder => reorderLevel != null && (stock['Negozio'] ?? 0) < reorderLevel!;

  DateTime? get nextExpiry {
    final dates = [for (final b in batches.values) if (b.qty > 0 && b.expiry != null) b.expiry!]..sort();
    return dates.firstOrNull;
  }

  List<BatchStock> batchStock(DateTime today) => [
        for (final e in batches.entries)
          if (e.value.qty > 0)
            BatchStock(
              batchNo: e.key,
              itemCode: code,
              itemName: name,
              warehouse: e.value.warehouse,
              quantity: e.value.qty,
              stockUom: 'Pz',
              expiryDate: e.value.expiry,
              daysToExpiry: e.value.expiry == null
                  ? null
                  : DateTime(e.value.expiry!.year, e.value.expiry!.month, e.value.expiry!.day).difference(today).inDays,
            ),
      ];
}
