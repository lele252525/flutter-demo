import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/buying_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';

/// Acquisti finti, in memoria, per provare l'app senza server.
///
/// Due fornitori e tre ordini: uno in ritardo (lenti a contatto, una confezione già
/// arrivata), uno da ricevere (astucci e montature) e una bozza. Ricevere la merce
/// muove davvero le giacenze del magazzino finto.
class FakeBuyingRepository implements BuyingRepository {
  FakeBuyingRepository(this._stock, {this.delay = const Duration(milliseconds: 300), DateTime Function()? now})
      : _now = now ?? DateTime.now {
    _seed();
  }

  final FakeStockRepository _stock;
  final Duration delay;
  final DateTime Function() _now;
  int _receipts = 0;
  int _orderCounter = 0;

  static const warehouse = 'Negozio';

  final _suppliers = <Supplier>[
    const Supplier(
      name: 'FOR-00001',
      supplierName: 'Lenti Italia Srl',
      paymentTerms: '60 gg data fattura fine mese',
      taxId: '01234567897',
      addressLine: 'Via dei Mille 12',
      pincode: '20100',
      city: 'Milano',
      province: 'MI',
      email: 'ordini@lentiitalia.example',
      phone: '02 1234567',
      contactPerson: 'Giulia Bassi',
      leadTimeDays: 5,
    ),
    const Supplier(
      name: 'FOR-00002',
      supplierName: 'Accessori Ottica Snc',
      paymentTerms: 'Rimessa diretta',
      taxId: '00743110157',
      city: 'Bologna',
      province: 'BO',
      phone: '051 765432',
      leadTimeDays: 3,
    ),
  ];

  late final _itemSuppliers = <ItemSupplier>[
    ItemSupplier(
      itemCode: 'LENTI-GIORN',
      itemName: _stock.fakeName('LENTI-GIORN'),
      stockUom: 'Pz',
      supplier: 'FOR-00001',
      supplierName: 'Lenti Italia Srl',
      supplierPartNo: 'LI-D30',
      uom: 'Conf',
      price: 300,
      isDefault: true,
      lastPurchaseRate: 10,
      lastPurchaseDate: _now().subtract(const Duration(days: 40)),
    ),
    ItemSupplier(
      itemCode: 'ASTUCCIO',
      itemName: _stock.fakeName('ASTUCCIO'),
      stockUom: 'Pz',
      supplier: 'FOR-00002',
      supplierName: 'Accessori Ottica Snc',
      price: 2.4,
      minOrderQty: 20,
      isDefault: true,
    ),
    ItemSupplier(
      itemCode: 'MONT-NER',
      itemName: _stock.fakeName('MONT-NER'),
      stockUom: 'Pz',
      supplier: 'FOR-00002',
      supplierName: 'Accessori Ottica Snc',
      price: 44,
      isDefault: true,
    ),
  ];

  final _orders = <_FakeOrder>[];

  Future<void> _wait() => Future.delayed(delay);

  DateTime get _today => DateTime(_now().year, _now().month, _now().day);

  String _nextOrder() => 'PUR-ORD-${_now().year}-${(++_orderCounter).toString().padLeft(5, '0')}';

  void _seed() {
    _orders.addAll([
      _FakeOrder(_nextOrder(), 'FOR-00001', _today.subtract(const Duration(days: 9)),
          _today.subtract(const Duration(days: 2)), PurchaseOrderStatus.toReceive, [
        _FakeLine('po1-1', 'LENTI-GIORN', 4, 'Conf', 30, 300)..received = 1,
      ]),
      _FakeOrder(_nextOrder(), 'FOR-00002', _today.subtract(const Duration(days: 1)),
          _today.add(const Duration(days: 3)), PurchaseOrderStatus.toReceive, [
        _FakeLine('po2-1', 'ASTUCCIO', 20, 'Pz', 1, 2.4),
        _FakeLine('po2-2', 'MONT-NER', 2, 'Pz', 1, 44),
        _FakeLine('po2-3', 'COLLIRIO', 10, 'Pz', 1, 4),
      ]),
      _FakeOrder(_nextOrder(), 'FOR-00002', _today, null, PurchaseOrderStatus.draft, [
        _FakeLine('po3-1', 'ASTUCCIO', 40, 'Pz', 1, 2.4),
      ]),
    ]);
  }

  Supplier _supplier(String name) =>
      _suppliers.where((s) => s.name == name).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  _FakeOrder _order(String name) =>
      _orders.where((o) => o.name == name).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  @override
  Future<List<SupplierSummary>> suppliers({String? query}) async {
    await _wait();
    final q = query?.trim().toLowerCase() ?? '';
    return [
      for (final s in _suppliers)
        if (q.isEmpty || s.supplierName.toLowerCase().contains(q) || s.name.toLowerCase().contains(q) ||
            (s.city ?? '').toLowerCase().contains(q))
          SupplierSummary(
            name: s.name,
            supplierName: s.supplierName,
            taxId: s.taxId,
            city: s.city,
            phone: s.phone,
            email: s.email,
            openOrders: _orders.where((o) => o.supplier == s.name && o.status == PurchaseOrderStatus.toReceive).length,
          ),
    ];
  }

  @override
  Future<Supplier> supplier(String name) async {
    await _wait();
    return _supplier(name);
  }

  @override
  Future<List<ItemSupplier>> supplierItems(String name) async {
    await _wait();
    return [for (final i in _itemSuppliers) if (i.supplier == name) i];
  }

  @override
  Future<List<PurchaseOrderSummary>> purchaseOrders({
    PurchaseOrderFilter filter = PurchaseOrderFilter.open,
    String? supplier,
  }) async {
    await _wait();
    return [
      for (final o in _orders.reversed)
        if ((supplier == null || o.supplier == supplier) &&
            switch (filter) {
              PurchaseOrderFilter.open => o.status == PurchaseOrderStatus.toReceive,
              PurchaseOrderFilter.late => _late(o),
              PurchaseOrderFilter.draft => o.status == PurchaseOrderStatus.draft,
              PurchaseOrderFilter.all => true,
            })
          PurchaseOrderSummary(
            name: o.name,
            supplier: o.supplier,
            supplierName: _supplier(o.supplier).supplierName,
            transactionDate: o.date,
            scheduleDate: o.schedule,
            status: o.status,
            grandTotal: _po(o).grandTotal,
            perReceived: _po(o).perReceived,
            late: _late(o),
            items: o.lines.length,
          ),
    ];
  }

  bool _late(_FakeOrder o) =>
      o.status == PurchaseOrderStatus.toReceive && o.schedule != null && o.schedule!.isBefore(_today);

  PurchaseOrder _po(_FakeOrder o) {
    final net = o.lines.fold(0.0, (sum, l) => sum + l.qty * l.rate);
    final ordered = o.lines.fold(0.0, (sum, l) => sum + l.qty * l.cf);
    final received = o.lines.fold(0.0, (sum, l) => sum + l.received * l.cf);
    return PurchaseOrder(
      name: o.name,
      supplier: o.supplier,
      supplierName: _supplier(o.supplier).supplierName,
      transactionDate: o.date,
      scheduleDate: o.schedule,
      status: o.status,
      warehouse: warehouse,
      netTotal: _round(net),
      totalTaxes: _round(net * 0.22),
      grandTotal: _round(net * 1.22),
      perReceived: ordered == 0 ? 0 : _round(received / ordered * 100),
      items: [
        for (final l in o.lines)
          PurchaseOrderLine(
            id: l.id,
            itemCode: l.item,
            itemName: _stock.fakeName(l.item),
            qty: l.qty,
            uom: l.uom,
            stockUom: 'Pz',
            conversionFactor: l.cf,
            stockQty: l.qty * l.cf,
            rate: l.rate,
            amount: _round(l.qty * l.rate),
            vatRate: 22,
            scheduleDate: o.schedule,
            warehouse: warehouse,
            receivedQty: l.received,
          ),
      ],
    );
  }

  double _round(double v) => (v * 100).roundToDouble() / 100;

  @override
  Future<PurchaseOrder> purchaseOrder(String name) async {
    await _wait();
    return _po(_order(name));
  }

  @override
  Future<PurchaseOrder> confirmPurchaseOrder(String name) async {
    await _wait();
    final o = _order(name);
    if (o.status != PurchaseOrderStatus.draft) {
      throw ValidationException("L'ordine $name non è una bozza");
    }
    o.status = PurchaseOrderStatus.toReceive;
    o.schedule ??= _today.add(Duration(days: _supplier(o.supplier).leadTimeDays));
    return _po(o);
  }

  @override
  Future<GoodsReceipt> receive(String order, List<ReceiptLine> lines, {String? deliveryNote}) async {
    await _wait();
    final o = _order(order);
    if (o.status != PurchaseOrderStatus.toReceive) {
      throw ValidationException("L'ordine $order non è da ricevere");
    }
    final real = [for (final l in lines) if (l.qty > 0) l];
    if (real.isEmpty) throw const ValidationException('Indica la quantità arrivata di almeno un articolo');
    for (final (index, l) in real.indexed) {
      final line = o.lines.where((x) => x.id == l.orderLine).firstOrNull;
      if (line == null) throw ValidationException("Riga ${index + 1}: ${l.itemCode} non è in quest'ordine");
      final pending = line.qty - line.received;
      if (l.qty > pending + 1e-9) {
        throw ValidationException('Riga ${index + 1}: di ${l.itemCode} restano da ricevere '
            '${_fmt(pending)} ${line.uom}, non ${_fmt(l.qty)}');
      }
      if (_stock.fakeNeedsBatch(line.item) && (l.batchNo ?? '').trim().isEmpty) {
        throw ValidationException('Riga ${index + 1}: indica il lotto di ${line.item}');
      }
    }
    final name = 'MAT-PRE-${_now().year}-${(++_receipts).toString().padLeft(5, '0')}';
    var total = 0.0;
    var qty = 0.0;
    for (final l in real) {
      final line = o.lines.firstWhere((x) => x.id == l.orderLine);
      line.received += l.qty;
      _stock.fakeMove(line.item, warehouse, l.qty * line.cf,
          rate: line.rate / line.cf, document: name, batchNo: l.batchNo?.trim(), expiry: l.expiryDate);
      total += l.qty * line.rate;
      qty += l.qty;
    }
    if (o.lines.every((x) => x.received >= x.qty - 1e-9)) o.status = PurchaseOrderStatus.completed;
    return GoodsReceipt(
        name: name, status: 'Completed', stockEntry: _stock.fakeEntryNumber(), totalQty: qty, netTotal: _round(total));
  }

  static String _fmt(double v) => v == v.roundToDouble() ? v.toInt().toString() : v.toString();

  @override
  Future<List<PurchaseProposal>> proposals() async {
    await _wait();
    // gli articoli senza giacenza o quasi, con l'eventuale fornitore abituale
    final out = <PurchaseProposal>[];
    for (final (code, need) in [('ASTUCCIO', 20.0), ('LENTE-ORG', 10.0)]) {
      final s = _itemSuppliers.where((i) => i.itemCode == code && i.isDefault).firstOrNull;
      final rate = s?.price ?? _stock.fakeCost(code);
      final qty = s != null && s.minOrderQty > need ? s.minOrderQty : need;
      out.add(PurchaseProposal(
        itemCode: code,
        itemName: _stock.fakeName(code),
        warehouse: warehouse,
        stockUom: 'Pz',
        actualQty: _stock.fakeStock(code, warehouse),
        projectedQty: _stock.fakeStock(code, warehouse),
        reorderLevel: need,
        neededStockQty: need,
        supplier: s?.supplier,
        supplierName: s?.supplierName,
        uom: s?.uom ?? 'Pz',
        qty: qty,
        rate: rate,
        amount: _round(qty * rate),
        leadTimeDays: s == null ? 0 : _supplier(s.supplier).leadTimeDays,
        priceSource: s?.price != null ? 'prezzo concordato con il fornitore' : "costo d'acquisto dell'articolo",
      ));
    }
    return out;
  }

  @override
  Future<List<String>> createOrders(List<PurchaseProposal> chosen, {Map<String, double> quantities = const {}}) async {
    await _wait();
    final bySupplier = <String, List<PurchaseProposal>>{};
    for (final p in chosen) {
      final qty = quantities[p.itemCode] ?? p.qty;
      if (qty <= 0) continue;
      if (p.supplier == null) throw ValidationException('Scegli il fornitore di ${p.itemCode}');
      bySupplier.putIfAbsent(p.supplier!, () => []).add(p);
    }
    if (bySupplier.isEmpty) throw const ValidationException("Scegli almeno un articolo da ordinare, con la quantità");
    final created = <String>[];
    for (final MapEntry(key: supplier, value: rows) in bySupplier.entries) {
      final name = _nextOrder();
      _orders.add(_FakeOrder(name, supplier, _today, null, PurchaseOrderStatus.draft, [
        for (final (i, p) in rows.indexed)
          _FakeLine('$name-$i', p.itemCode, quantities[p.itemCode] ?? p.qty, p.uom, p.conversionFactor, p.rate),
      ]));
      created.add(name);
    }
    return created;
  }
}

class _FakeOrder {
  _FakeOrder(this.name, this.supplier, this.date, this.schedule, this.status, this.lines);

  final String name;
  final String supplier;
  final DateTime date;
  DateTime? schedule;
  PurchaseOrderStatus status;
  final List<_FakeLine> lines;
}

class _FakeLine {
  _FakeLine(this.id, this.item, this.qty, this.uom, this.cf, this.rate);

  final String id;
  final String item;
  final double qty;
  final String uom;
  final double cf;
  final double rate;
  double received = 0;
}
