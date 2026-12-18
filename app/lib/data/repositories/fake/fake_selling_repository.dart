import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/selling_repository.dart';

/// Vendite finte, in memoria, per provare l'app senza server.
///
/// Tre clienti e tre ordini: uno in ritardo (lenti a contatto, una confezione già
/// consegnata), uno da consegnare (occhiali e collirio) e una bozza. Spedire la merce
/// muove davvero le giacenze del magazzino finto e crea il DDT con il suo numero.
class FakeSellingRepository implements SellingRepository {
  FakeSellingRepository(this._stock, {this.delay = const Duration(milliseconds: 300), DateTime Function()? now})
      : _now = now ?? DateTime.now {
    _seed();
  }

  final FakeStockRepository _stock;
  final Duration delay;
  final DateTime Function() _now;
  int _ddtCounter = 0;
  int _lineCounter = 0;

  static const warehouse = 'Negozio';

  final _customers = <Customer>[
    const Customer(
      name: 'CLI-00001',
      customerName: 'Studio Optometrico Verdi Snc',
      paymentTerms: '30 gg data fattura fine mese',
      taxId: '02987654320',
      addressLine: 'Via Garibaldi 8',
      pincode: '20121',
      city: 'Milano',
      province: 'MI',
      email: 'amministrazione@studioverdi.example',
      phone: '02 7654321',
      sdiCode: 'M5UXCR1',
      contactPerson: 'Marco Verdi',
      discountPct: 5,
    ),
    const Customer(
      name: 'CLI-00002',
      customerName: 'Centro Vista Bergamo Srl',
      paymentTerms: '60 gg data fattura fine mese',
      taxId: '08123456702',
      addressLine: 'Viale Papa Giovanni 20',
      pincode: '24121',
      city: 'Bergamo',
      province: 'BG',
      phone: '035 123456',
      sdiCode: '0000000',
      pec: 'centrovista@pec.example',
    ),
    const Customer(
      name: 'CLI-00003',
      customerName: 'Laura Neri',
      paymentTerms: 'Rimessa diretta',
      individual: true,
      fiscalCode: 'NRELRA80A41F205X',
      city: 'Milano',
      province: 'MI',
      phone: '333 1234567',
    ),
  ];

  final _orders = <_Order>[];
  final _notes = <DeliveryNote>[];

  void _seed() {
    final today = DateTime(_now().year, _now().month, _now().day);
    _orders.addAll([
      _Order('SAL-ORD-${today.year}-00001', 'CLI-00001', today.subtract(const Duration(days: 12)),
          today.subtract(const Duration(days: 2)), SalesOrderStatus.toDeliverAndBill, [
        _line('LENTI-GIORN', 3, 'Conf', 30, 30, delivered: 1, discount: 5),
      ]),
      _Order('SAL-ORD-${today.year}-00002', 'CLI-00002', today.subtract(const Duration(days: 3)),
          today.add(const Duration(days: 4)), SalesOrderStatus.toDeliverAndBill, [
        _line('OCC-SOLE-01', 2, 'Pz', 1, 79),
        _line('COLLIRIO', 6, 'Pz', 1, 10),
      ]),
      _Order('SAL-ORD-${today.year}-00003', 'CLI-00003', today, null, SalesOrderStatus.draft, [
        _line('MONT-NER', 1, 'Pz', 1, 120),
      ]),
    ]);
    _ddtCounter = 1;
    _notes.add(DeliveryNote(
      name: 'DDT-${today.year}-00001',
      customer: 'CLI-00001',
      customerName: 'Studio Optometrico Verdi Snc',
      postingDate: today.subtract(const Duration(days: 5)),
      status: DeliveryNoteStatus.toBill,
      warehouse: warehouse,
      transportReason: 'Vendita',
      transportBy: 'Mittente',
      packages: 1,
      numbered: true,
      netTotal: 28.5,
      grandTotal: 34.77,
      items: [
        DeliveryNoteLine(
            itemCode: 'LENTI-GIORN',
            itemName: _stock.fakeName('LENTI-GIORN'),
            qty: 1,
            uom: 'Conf',
            amount: 28.5,
            salesOrder: 'SAL-ORD-${today.year}-00001'),
      ],
    ));
  }

  _Line _line(String code, double qty, String uom, double cf, double rate,
          {double delivered = 0, double discount = 0}) =>
      _Line('riga-${++_lineCounter}', code, qty, uom, cf, rate, discount, delivered);

  Future<void> _wait() => Future.delayed(delay);

  Customer _customer(String name) =>
      _customers.where((c) => c.name == name).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  _Order _order(String name) =>
      _orders.where((o) => o.name == name).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));

  @override
  Future<List<CustomerSummary>> customers({String? query}) async {
    await _wait();
    final q = query?.trim().toLowerCase() ?? '';
    return [
      for (final c in _customers)
        if (q.isEmpty ||
            c.customerName.toLowerCase().contains(q) ||
            c.name.toLowerCase().contains(q) ||
            (c.city ?? '').toLowerCase().contains(q) ||
            (c.taxId ?? '').contains(q))
          CustomerSummary(
            name: c.name,
            customerName: c.customerName,
            taxId: c.taxId,
            city: c.city,
            phone: c.phone,
            email: c.email,
            openOrders: _orders.where((o) => o.customer == c.name && o.status.toShip).length,
            toBill: _notes.where((n) => n.customer == c.name && n.status == DeliveryNoteStatus.toBill).length,
          ),
    ];
  }

  @override
  Future<Customer> customer(String name) async {
    await _wait();
    return _customer(name);
  }

  @override
  Future<List<SalesOrderSummary>> salesOrders({
    SalesOrderFilter filter = SalesOrderFilter.toDeliver,
    String? customer,
  }) async {
    await _wait();
    final today = _now();
    return [
      for (final o in _orders)
        if ((customer == null || o.customer == customer) &&
            switch (filter) {
              SalesOrderFilter.toDeliver => o.status.toShip,
              SalesOrderFilter.late => _view(o).isLateOn(today),
              SalesOrderFilter.draft => o.status == SalesOrderStatus.draft,
              SalesOrderFilter.all => true,
            })
          _summary(o, today),
    ];
  }

  SalesOrderSummary _summary(_Order o, DateTime today) {
    final v = _view(o);
    return SalesOrderSummary(
      name: o.name,
      customer: o.customer,
      customerName: v.customerName,
      transactionDate: o.date,
      deliveryDate: o.deliveryDate,
      status: o.status,
      grandTotal: v.grandTotal,
      perDelivered: v.perDelivered,
      late: v.isLateOn(today),
    );
  }

  SalesOrder _view(_Order o) {
    final lines = [
      for (final l in o.lines)
        SalesOrderLine(
          id: l.id,
          itemCode: l.item,
          itemName: _stock.fakeName(l.item),
          qty: l.qty,
          uom: l.uom,
          stockUom: 'Pz',
          conversionFactor: l.cf,
          stockQty: l.qty * l.cf,
          rate: l.rate,
          discountPct: l.discount,
          amount: _round(l.qty * l.rate * (1 - l.discount / 100)),
          vatRate: 22,
          warehouse: warehouse,
          deliveredQty: l.delivered,
          actualQty: _stock.fakeStock(l.item, warehouse),
        ),
    ];
    final net = _round(lines.fold(0.0, (s, l) => s + l.amount));
    final ordered = o.lines.fold(0.0, (s, l) => s + l.qty * l.cf);
    final delivered = o.lines.fold(0.0, (s, l) => s + (l.delivered < l.qty ? l.delivered : l.qty) * l.cf);
    return SalesOrder(
      name: o.name,
      customer: o.customer,
      customerName: _customer(o.customer).customerName,
      transactionDate: o.date,
      deliveryDate: o.deliveryDate,
      warehouse: warehouse,
      status: o.status,
      netTotal: net,
      totalTaxes: _round(net * 0.22),
      grandTotal: _round(net * 1.22),
      perDelivered: ordered == 0 ? 0 : _round(delivered / ordered * 100),
      items: lines,
    );
  }

  static double _round(double v) => (v * 100).roundToDouble() / 100;

  @override
  Future<SalesOrder> salesOrder(String name) async {
    await _wait();
    return _view(_order(name));
  }

  @override
  Future<SalesOrder> confirmSalesOrder(String name) async {
    await _wait();
    final o = _order(name);
    if (o.status != SalesOrderStatus.draft) throw ValidationException("L'ordine $name non è una bozza");
    o.status = SalesOrderStatus.toDeliverAndBill;
    return _view(o);
  }

  @override
  Future<DeliveryNote> ship(String order, List<ShipLine> lines, {Shipment shipment = const Shipment()}) async {
    await _wait();
    final o = _order(order);
    if (!o.status.toShip) throw ValidationException("L'ordine $order non è da consegnare");
    final real = [for (final l in lines) if (l.qty > 0) l];
    if (real.isEmpty) throw const ValidationException('Indica la quantità da spedire di almeno un articolo');
    for (final (index, l) in real.indexed) {
      final line = o.lines.where((x) => x.id == l.orderLine).firstOrNull;
      if (line == null) throw ValidationException("Riga ${index + 1}: ${l.itemCode} non è in quest'ordine");
      final pending = line.qty - line.delivered;
      if (l.qty > pending + 1e-9) {
        throw ValidationException('Riga ${index + 1}: di ${l.itemCode} restano da consegnare '
            '${_fmt(pending)} ${line.uom}, non ${_fmt(l.qty)}');
      }
      final available = _stock.fakeStock(line.item, warehouse);
      if (l.qty * line.cf > available + 1e-9) {
        throw ValidationException('Riga ${index + 1}: in $warehouse di ${l.itemCode} ci sono solo '
            '${_fmt(available)} Pz');
      }
    }
    final today = _now();
    final name = 'DDT-${today.year}-${(++_ddtCounter).toString().padLeft(5, '0')}';
    final items = <DeliveryNoteLine>[];
    var net = 0.0;
    for (final l in real) {
      final line = o.lines.firstWhere((x) => x.id == l.orderLine);
      line.delivered += l.qty;
      _stock.fakeMove(line.item, warehouse, -l.qty * line.cf, document: name);
      final amount = _round(l.qty * line.rate * (1 - line.discount / 100));
      net += amount;
      items.add(DeliveryNoteLine(
          itemCode: line.item,
          itemName: _stock.fakeName(line.item),
          qty: l.qty,
          uom: line.uom,
          amount: amount,
          salesOrder: o.name));
    }
    if (o.lines.every((x) => x.delivered >= x.qty - 1e-9)) o.status = SalesOrderStatus.toBill;
    final note = DeliveryNote(
      name: name,
      customer: o.customer,
      customerName: _customer(o.customer).customerName,
      postingDate: DateTime(today.year, today.month, today.day),
      status: DeliveryNoteStatus.toBill,
      warehouse: warehouse,
      transportReason: 'Vendita',
      transportBy: shipment.transportBy,
      carrier: shipment.carrier,
      packages: shipment.packages,
      grossWeight: shipment.grossWeight,
      goodsAppearance: shipment.goodsAppearance,
      numbered: true,
      netTotal: _round(net),
      grandTotal: _round(net * 1.22),
      stockEntry: _stock.fakeEntryNumber(),
      remarks: shipment.remarks,
      items: items,
    );
    _notes.insert(0, note);
    return note;
  }

  static String _fmt(double v) => v == v.roundToDouble() ? v.toInt().toString() : v.toString();

  @override
  Future<List<DeliveryNoteSummary>> deliveryNotes({
    DeliveryNoteFilter filter = DeliveryNoteFilter.all,
    String? customer,
  }) async {
    await _wait();
    return [
      for (final n in _notes)
        if ((customer == null || n.customer == customer) &&
            switch (filter) {
              DeliveryNoteFilter.all => true,
              DeliveryNoteFilter.draft => n.status == DeliveryNoteStatus.draft,
              DeliveryNoteFilter.toBill => n.status == DeliveryNoteStatus.toBill,
              DeliveryNoteFilter.returns => n.isReturn,
            })
          DeliveryNoteSummary(
            name: n.name,
            customer: n.customer,
            customerName: n.customerName,
            postingDate: n.postingDate,
            transportReason: n.transportReason,
            isReturn: n.isReturn,
            status: n.status,
            grandTotal: n.grandTotal,
            packages: n.packages,
            orders: {for (final i in n.items) ?i.salesOrder}.join(', '),
          ),
    ];
  }

  @override
  Future<DeliveryNote> deliveryNote(String name) async {
    await _wait();
    return _notes.where((n) => n.name == name).firstOrNull ?? (throw const ServerException(404, 'NOT_FOUND'));
  }
}

class _Order {
  _Order(this.name, this.customer, this.date, this.deliveryDate, this.status, this.lines);

  final String name;
  final String customer;
  final DateTime date;
  final DateTime? deliveryDate;
  SalesOrderStatus status;
  final List<_Line> lines;
}

class _Line {
  _Line(this.id, this.item, this.qty, this.uom, this.cf, this.rate, this.discount, this.delivered);

  final String id;
  final String item;
  final double qty;
  final String uom;
  final double cf;
  final double rate;
  final double discount;
  double delivered;
}
