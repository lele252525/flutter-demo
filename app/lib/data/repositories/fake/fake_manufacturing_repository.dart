import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/manufacturing_repository.dart';

/// Produzione finta, in memoria, per provare l'app senza server.
///
/// Una distinta sola: l'occhiale da vista completo = 1 montatura nera + 2 lenti organiche,
/// con il montaggio delle lenti (20 minuti a 30 €/ora = 10 € al pezzo).
/// Le giacenze sono quelle del magazzino finto: produrre le muove davvero.
class FakeManufacturingRepository implements ManufacturingRepository {
  FakeManufacturingRepository(this._stock, {this.delay = const Duration(milliseconds: 300), DateTime Function()? now})
      : _now = now ?? DateTime.now;

  final FakeStockRepository _stock;
  final Duration delay;
  final DateTime Function() _now;
  int _counter = 0;

  static const warehouse = 'Negozio';
  static const bomName = 'BOM-OCC-VISTA-001';

  /// Componenti per 1 pezzo: codice → quantità.
  static const _components = {'MONT-NER': 1.0, 'LENTE-ORG': 2.0};

  /// Montaggio: minuti per pezzo e costo orario.
  static const _minutes = 20.0;
  static const _hourRate = 30.0;

  final List<WorkOrder> _orders = [];

  Future<void> _wait() => Future.delayed(delay);

  double get _labourPerUnit => _minutes * _hourRate / 60;

  double get _materialPerUnit =>
      _components.entries.fold(0.0, (sum, e) => sum + e.value * _stock.fakeCost(e.key));

  double _round(double v, [int decimals = 2]) {
    final f = [1, 10, 100, 1000, 10000][decimals];
    return (v * f).roundToDouble() / f;
  }

  BomSummary get _summary => BomSummary(
        name: bomName,
        item: 'OCC-VISTA',
        itemName: _stock.fakeName('OCC-VISTA'),
        version: 1,
        status: BomStatus.released,
        quantity: 1,
        components: _components.length,
        operations: 1,
        category: 'Prodotti',
      );

  void _requireBom(String name) {
    if (name != bomName) throw const ServerException(404, 'NOT_FOUND');
  }

  @override
  Future<List<BomSummary>> boms({String? query, bool releasedOnly = false}) async {
    await _wait();
    final q = query?.trim().toLowerCase() ?? '';
    final s = _summary;
    return [if (q.isEmpty || s.item.toLowerCase().contains(q) || s.itemName.toLowerCase().contains(q)) s];
  }

  @override
  Future<List<BomSummary>> bomsOf(String itemCode) async {
    await _wait();
    return [if (itemCode == 'OCC-VISTA') _summary];
  }

  @override
  Future<BomDetail> bom(String name) async {
    await _wait();
    _requireBom(name);
    return BomDetail(
      name: bomName,
      item: 'OCC-VISTA',
      itemName: _stock.fakeName('OCC-VISTA'),
      stockUom: 'Pz',
      version: 1,
      status: BomStatus.released,
      quantity: 1,
      rows: [
        for (final e in _components.entries)
          BomRow(itemCode: e.key, itemName: _stock.fakeName(e.key), stockUom: 'Pz', qty: e.value, uom: 'Pz'),
      ],
      operations: const [
        BomOperation(workstation: 'Laboratorio', description: 'Montaggio lenti', setupTime: 0, timePerUnit: _minutes),
      ],
      standardCost: _round(_materialPerUnit + _labourPerUnit, 4),
      materialCostPerUnit: _round(_materialPerUnit, 4),
      labourCostPerUnit: _labourPerUnit,
      minutesPerUnit: _minutes,
    );
  }

  @override
  Future<BomCosts> costs(String name, {double? quantity}) async {
    await _wait();
    _requireBom(name);
    final q = quantity ?? 1;
    final material = _round(_materialPerUnit * q);
    final labour = _round(_labourPerUnit * q);
    return BomCosts(
      quantity: q,
      materialCost: material,
      labourCost: labour,
      totalCost: material + labour,
      unitCost: _round((material + labour) / q, 4),
      byCategory: [CategoryCost(description: 'Prodotti', cost: material, percent: 100, materials: _components.length)],
    );
  }

  @override
  Future<Requirements> requirements(String name, double quantity, {String? warehouse}) async {
    await _wait();
    _requireBom(name);
    return _requirements(quantity, warehouse);
  }

  Requirements _requirements(double quantity, String? where) {
    final rows = [
      for (final e in _components.entries)
        () {
          final needed = e.value * quantity;
          final stock = _stock.fakeStock(e.key, where);
          final reserved = _reserved(e.key);
          final shortage = needed - (stock - reserved);
          return Requirement(
            itemCode: e.key,
            itemName: _stock.fakeName(e.key),
            stockUom: 'Pz',
            required: needed,
            stock: stock,
            reserved: reserved,
            shortage: shortage > 0 ? shortage : 0,
          );
        }(),
    ];
    return Requirements(quantity: quantity, components: rows, producible: rows.every((r) => r.shortage == 0));
  }

  /// Impegnato dalle bozze.
  double _reserved(String code) => _orders
      .where((o) => o.isDraft)
      .expand((o) => o.items)
      .where((i) => i.itemCode == code)
      .fold(0.0, (sum, i) => sum + i.consumedQty);

  @override
  Future<WorkOrder> produce(String bom, double quantity, {String? warehouse, bool confirm = true}) async {
    await _wait();
    _requireBom(bom);
    if (quantity <= 0) throw const ValidationException('La quantità da produrre deve essere maggiore di zero');
    final where = warehouse ?? FakeManufacturingRepository.warehouse;
    final number = 'MFG-WO-${_now().year}-${(++_counter).toString().padLeft(5, '0')}';
    final standard = _round(_materialPerUnit + _labourPerUnit, 4);
    var order = WorkOrder(
      name: number,
      postingDate: _now(),
      item: 'OCC-VISTA',
      itemName: _stock.fakeName('OCC-VISTA'),
      stockUom: 'Pz',
      bom: bom,
      qty: quantity,
      warehouse: where,
      status: WorkOrderStatus.draft,
      standardCost: standard,
      materialCost: 0,
      operatingCost: 0,
      unitCost: 0,
      items: [
        for (final (i, e) in _components.entries.indexed)
          WorkOrderItem(
            id: '$number-$i',
            itemCode: e.key,
            itemName: _stock.fakeName(e.key),
            stockUom: 'Pz',
            requiredQty: e.value * quantity,
            consumedQty: e.value * quantity,
          ),
      ],
    );
    if (confirm) order = _complete(order);
    _orders.insert(0, order);
    return order;
  }

  /// Come il gestionale: se manca qualcosa non si muove niente; poi componenti fuori
  /// al costo medio, prodotto dentro a (materiali + lavorazioni) / quantità.
  WorkOrder _complete(WorkOrder o) {
    for (final i in o.items) {
      final available = _stock.fakeStock(i.itemCode, o.warehouse);
      if (available < i.consumedQty) {
        throw ValidationException(
            'Mancano ${_fmt(i.consumedQty - available)} Pz di ${i.itemCode} in ${o.warehouse} per produrre');
      }
    }
    final entry = _stock.fakeEntryNumber();
    var material = 0.0;
    for (final i in o.items) {
      material += i.consumedQty * _stock.fakeCost(i.itemCode);
      _stock.fakeMove(i.itemCode, o.warehouse, -i.consumedQty, document: entry);
    }
    material = _round(material);
    final labour = _round(_labourPerUnit * o.qty);
    final unit = _round((material + labour) / o.qty, 4);
    _stock.fakeMove(o.item, o.warehouse, o.qty, rate: unit, document: entry);
    return WorkOrder(
      name: o.name,
      postingDate: o.postingDate,
      item: o.item,
      itemName: o.itemName,
      stockUom: o.stockUom,
      bom: o.bom,
      qty: o.qty,
      warehouse: o.warehouse,
      status: WorkOrderStatus.completed,
      standardCost: o.standardCost,
      materialCost: material,
      operatingCost: labour,
      unitCost: unit,
      stockEntry: entry,
      items: o.items,
    );
  }

  static String _fmt(double v) => v == v.roundToDouble() ? v.toInt().toString() : v.toString();

  @override
  Future<List<WorkOrderSummary>> workOrders({WorkOrderStatus? status}) async {
    await _wait();
    return [
      for (final o in _orders)
        if (status == null || o.status == status)
          WorkOrderSummary(
            name: o.name,
            postingDate: o.postingDate,
            item: o.item,
            itemName: o.itemName,
            stockUom: o.stockUom,
            qty: o.qty,
            warehouse: o.warehouse,
            status: o.status,
            standardCost: o.standardCost,
            unitCost: o.unitCost,
          ),
    ];
  }

  WorkOrder _find(String name) =>
      _orders.where((o) => o.name == name).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  @override
  Future<WorkOrder> workOrder(String name) async {
    await _wait();
    return _find(name);
  }

  @override
  Future<WorkOrder> confirmWorkOrder(String name) async {
    await _wait();
    final order = _find(name);
    if (!order.isDraft) throw const ValidationException("L'ordine non è in bozza");
    final done = _complete(order);
    _orders[_orders.indexOf(order)] = done;
    return done;
  }
}
