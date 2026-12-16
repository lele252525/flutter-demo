import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';

/// Magazzino finto, in memoria: serve senza server (`flutter run` semplice) e nei test.
/// Il costo è un costo medio semplice: il calcolo vero (FIFO, LIFO, …) lo fa il backend.
class FakeStockRepository implements StockRepository {
  FakeStockRepository({this.delay = const Duration(milliseconds: 300)});

  final Duration delay;
  int _counter = 0;

  final List<_FakeItem> _items = [
    _FakeItem('OCC-SOLE-01', 'Occhiali da sole Aviator', price: 89, cost: 35,
        barcodes: {'8001234567897': 'Pz'}, stock: {'Negozio': 6}),
    _FakeItem('LENTI-GIORN', 'Lenti a contatto giornaliere', price: 25, cost: 11,
        barcodes: {'8000000000017': 'Conf'}, packs: {'Conf': 30}, stock: {'Negozio': 90, 'Magazzino': 300}),
    _FakeItem('ASTUCCIO', 'Astuccio rigido', price: 9, cost: 2.5, stock: {}),
  ];

  final List<(String, StockMovement)> _movements = [];

  Future<void> _wait() => Future.delayed(delay);

  _FakeItem _find(String code) =>
      _items.where((i) => i.code == code).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  @override
  Future<List<StockItem>> searchItems({String? query}) async {
    await _wait();
    final q = query?.trim().toLowerCase() ?? '';
    return [
      for (final i in _items)
        if (q.isEmpty ||
            i.name.toLowerCase().contains(q) ||
            i.code.toLowerCase().contains(q) ||
            i.barcodes.keys.contains(q))
          i.toRow(),
    ];
  }

  @override
  Future<ItemDetail> item(String code) async {
    await _wait();
    return _find(code).toDetail();
  }

  @override
  Future<ItemDetail?> itemByBarcode(String barcode) async {
    await _wait();
    return _items.where((i) => i.barcodes.containsKey(barcode.trim())).firstOrNull?.toDetail();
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

  @override
  Future<ReceiptResult> receive({
    required Warehouse warehouse,
    required List<ReceiptLine> lines,
    String? notes,
  }) async {
    await _wait();
    if (lines.isEmpty) throw const ValidationException('Aggiungi almeno un articolo');
    final number = 'MAT-STE-${DateTime.now().year}-${(++_counter).toString().padLeft(5, '0')}';
    var total = 0.0;
    for (final line in lines) {
      final item = _find(line.itemCode);
      final factor = item.packs[line.uom] ?? 1;
      final qty = line.quantity * factor;
      final rate = (line.unitCost ?? item.cost * factor) / factor;
      final before = item.totalQty;
      item.cost = before + qty == 0 ? rate : (before * item.cost + qty * rate) / (before + qty);
      item.stock[warehouse.name] = (item.stock[warehouse.name] ?? 0) + qty;
      total += qty * rate;
      _movements.add((
        item.code,
        StockMovement(
          date: DateTime.now(),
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
}

class _FakeItem {
  _FakeItem(this.code, this.name,
      {required this.price, required this.cost, this.barcodes = const {}, this.packs = const {}, required this.stock});

  final String code;
  final String name;
  final double price;
  double cost;
  final Map<String, String> barcodes;
  final Map<String, double> packs;
  final Map<String, double> stock;

  double get totalQty => stock.values.fold(0, (a, b) => a + b);

  StockItem toRow() => StockItem(
        code: code,
        name: name,
        group: 'Prodotti',
        stockUom: 'Pz',
        quantity: totalQty,
        stockValue: totalQty * cost,
        price: price,
      );

  ItemDetail toDetail() => ItemDetail(
        code: code,
        name: name,
        group: 'Prodotti',
        stockUom: 'Pz',
        price: price,
        cost: cost,
        barcodes: [for (final e in barcodes.entries) (code: e.key, uom: e.value)],
        packs: [for (final e in packs.entries) (uom: e.key, factor: e.value)],
        stock: [
          for (final e in stock.entries)
            WarehouseStock(warehouse: e.key, quantity: e.value, unitCost: cost, value: e.value * cost),
        ],
        prices: [(priceList: 'Listino vendita', uom: 'Pz', price: price, selling: true)],
      );
}
