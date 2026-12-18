/// Modelli delle vendite: clienti, ordini dei clienti e DDT del gestionale
/// (`/api/manage/erp/customers`, `/sales-orders`, `/delivery-notes`).
///
/// Come per gli acquisti: classi di sola lettura con `fromJson` scritto a mano
/// (≈ DTO Java con il loro mapper). Offerte, fatture e incassi sono nel gestionale web.
library;

double _num(Object? value) => (value as num?)?.toDouble() ?? 0;

double? _numOrNull(Object? value) => (value as num?)?.toDouble();

DateTime? _date(Object? value) => value == null ? null : DateTime.parse(value as String);

List<T> _list<T>(Object? value, T Function(Map<String, dynamic>) map) =>
    [for (final e in (value as List<dynamic>? ?? const [])) map(e as Map<String, dynamic>)];

/// Stato di un ordine del cliente.
enum SalesOrderStatus {
  draft('Draft'),
  toDeliverAndBill('To Deliver and Bill'),
  toDeliver('To Deliver'),
  toBill('To Bill'),
  completed('Completed'),
  closed('Closed'),
  cancelled('Cancelled');

  const SalesOrderStatus(this.apiValue);

  final String apiValue;

  static SalesOrderStatus parse(String? value) =>
      SalesOrderStatus.values.firstWhere((s) => s.apiValue == value, orElse: () => SalesOrderStatus.draft);

  /// C'è ancora merce da consegnare.
  bool get toShip => this == toDeliverAndBill || this == toDeliver;
}

/// Quali ordini mostrare nell'elenco.
enum SalesOrderFilter {
  /// Da consegnare (anche in parte).
  toDeliver('to_deliver'),

  /// Da consegnare con la data di consegna già passata.
  late('late'),
  draft('Draft'),
  all(null);

  const SalesOrderFilter(this.apiValue);

  final String? apiValue;
}

/// Stato di un DDT.
enum DeliveryNoteStatus {
  draft('Draft'),
  toBill('To Bill'),
  completed('Completed'),
  cancelled('Cancelled');

  const DeliveryNoteStatus(this.apiValue);

  final String apiValue;

  static DeliveryNoteStatus parse(String? value) =>
      DeliveryNoteStatus.values.firstWhere((s) => s.apiValue == value, orElse: () => DeliveryNoteStatus.draft);
}

/// Quali DDT mostrare nell'elenco.
enum DeliveryNoteFilter {
  all(null),
  draft('Draft'),
  toBill('To Bill'),
  returns('returns');

  const DeliveryNoteFilter(this.apiValue);

  final String? apiValue;
}

/// Una riga dell'elenco clienti.
class CustomerSummary {
  const CustomerSummary({
    required this.name,
    required this.customerName,
    this.taxId,
    this.city,
    this.phone,
    this.email,
    this.disabled = false,
    this.openOrders = 0,
    this.toBill = 0,
    this.outstanding = 0,
    this.overdue = 0,
  });

  factory CustomerSummary.fromJson(Map<String, dynamic> json) => CustomerSummary(
        name: json['name'] as String,
        customerName: json['customer_name'] as String,
        taxId: json['tax_id'] as String?,
        city: json['city'] as String?,
        phone: json['phone'] as String?,
        email: json['email'] as String?,
        disabled: json['disabled'] as bool? ?? false,
        openOrders: (json['open_orders'] as num?)?.toInt() ?? 0,
        toBill: (json['to_bill'] as num?)?.toInt() ?? 0,
        outstanding: _num(json['outstanding']),
        overdue: _num(json['overdue']),
      );

  final String name;
  final String customerName;
  final String? taxId;
  final String? city;
  final String? phone;
  final String? email;
  final bool disabled;

  /// Ordini ancora da consegnare.
  final int openOrders;

  /// DDT da fatturare.
  final int toBill;

  /// Da incassare (lo vede solo il titolare: per il commesso è 0).
  final double outstanding;
  final double overdue;
}

/// Scheda di un cliente.
class Customer {
  const Customer({
    required this.name,
    required this.customerName,
    required this.paymentTerms,
    this.individual = false,
    this.taxId,
    this.fiscalCode,
    this.addressLine,
    this.pincode,
    this.city,
    this.province,
    this.email,
    this.phone,
    this.pec,
    this.sdiCode,
    this.contactPerson,
    this.discountPct = 0,
    this.priceList,
    this.notes,
    this.disabled = false,
  });

  factory Customer.fromJson(Map<String, dynamic> json) => Customer(
        name: json['name'] as String,
        customerName: json['customer_name'] as String,
        paymentTerms: json['payment_terms'] as String? ?? '',
        individual: json['individual'] as bool? ?? false,
        taxId: json['tax_id'] as String?,
        fiscalCode: json['fiscal_code'] as String?,
        addressLine: json['address_line'] as String?,
        pincode: json['pincode'] as String?,
        city: json['city'] as String?,
        province: json['province'] as String?,
        email: json['email'] as String?,
        phone: json['phone'] as String?,
        pec: json['pec'] as String?,
        sdiCode: json['sdi_code'] as String?,
        contactPerson: json['contact_person'] as String?,
        discountPct: _num(json['discount_pct']),
        priceList: json['price_list'] as String?,
        notes: json['notes'] as String?,
        disabled: json['disabled'] as bool? ?? false,
      );

  final String name;
  final String customerName;

  /// Già scritti per esteso dal gestionale: "30 gg data fattura fine mese".
  final String paymentTerms;
  final bool individual;
  final String? taxId;
  final String? fiscalCode;
  final String? addressLine;
  final String? pincode;
  final String? city;
  final String? province;
  final String? email;
  final String? phone;
  final String? pec;
  final String? sdiCode;
  final String? contactPerson;
  final double discountPct;
  final String? priceList;
  final String? notes;
  final bool disabled;

  /// "20121 Milano (MI)".
  String get place => [
        ?pincode,
        ?city,
        if (province != null) '($province)',
      ].join(' ');
}

/// Una riga dell'elenco ordini dei clienti.
class SalesOrderSummary {
  const SalesOrderSummary({
    required this.name,
    required this.customer,
    required this.customerName,
    required this.transactionDate,
    required this.status,
    this.deliveryDate,
    this.grandTotal = 0,
    this.perDelivered = 0,
    this.perBilled = 0,
    this.late = false,
  });

  factory SalesOrderSummary.fromJson(Map<String, dynamic> json) => SalesOrderSummary(
        name: json['name'] as String,
        customer: json['customer'] as String,
        customerName: json['customer_name'] as String,
        transactionDate: DateTime.parse(json['transaction_date'] as String),
        deliveryDate: _date(json['delivery_date']),
        status: SalesOrderStatus.parse(json['status'] as String?),
        grandTotal: _num(json['grand_total']),
        perDelivered: _num(json['per_delivered']),
        perBilled: _num(json['per_billed']),
        late: json['late'] as bool? ?? false,
      );

  final String name;
  final String customer;
  final String customerName;
  final DateTime transactionDate;
  final DateTime? deliveryDate;
  final SalesOrderStatus status;
  final double grandTotal;
  final double perDelivered;
  final double perBilled;

  /// Da consegnare e con la data di consegna passata.
  final bool late;
}

/// Una riga di un ordine del cliente.
class SalesOrderLine {
  const SalesOrderLine({
    required this.id,
    required this.itemCode,
    required this.itemName,
    required this.qty,
    required this.uom,
    required this.stockUom,
    this.conversionFactor = 1,
    this.stockQty = 0,
    this.rate = 0,
    this.discountPct = 0,
    this.amount = 0,
    this.vatRate = 0,
    this.deliveryDate,
    this.warehouse,
    this.deliveredQty = 0,
    this.billedQty = 0,
    this.actualQty = 0,
    this.remarks,
  });

  factory SalesOrderLine.fromJson(Map<String, dynamic> json) => SalesOrderLine(
        id: json['name'] as String,
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String? ?? json['item_code'] as String,
        qty: _num(json['qty']),
        uom: json['uom'] as String,
        stockUom: json['stock_uom'] as String? ?? json['uom'] as String,
        conversionFactor: _numOrNull(json['conversion_factor']) ?? 1,
        stockQty: _num(json['stock_qty']),
        rate: _num(json['rate']),
        discountPct: _num(json['discount_pct']),
        amount: _num(json['amount']),
        vatRate: _num(json['vat_rate']),
        deliveryDate: _date(json['delivery_date']),
        warehouse: json['warehouse'] as String?,
        deliveredQty: _num(json['delivered_qty']),
        billedQty: _num(json['billed_qty']),
        actualQty: _num(json['actual_qty']),
        remarks: json['remarks'] as String?,
      );

  /// Identificativo della riga (serve al DDT per agganciarla).
  final String id;
  final String itemCode;
  final String itemName;
  final double qty;
  final String uom;
  final String stockUom;
  final double conversionFactor;
  final double stockQty;
  final double rate;
  final double discountPct;
  final double amount;
  final double vatRate;
  final DateTime? deliveryDate;
  final String? warehouse;

  /// Già consegnato, nell'unità della riga.
  final double deliveredQty;
  final double billedQty;

  /// Giacenza dell'articolo nel magazzino della riga (unità di magazzino).
  final double actualQty;
  final String? remarks;

  /// Ancora da consegnare, nell'unità della riga.
  double get pendingQty {
    final p = qty - deliveredQty;
    return p > 0 ? double.parse(p.toStringAsFixed(6)) : 0;
  }

  /// Prezzo netto di sconto.
  double get netRate => rate * (1 - discountPct / 100);

  /// La giacenza non basta per quello che resta da consegnare.
  bool get shortage => actualQty + 1e-9 < pendingQty * conversionFactor;
}

/// Un ordine del cliente con le sue righe.
class SalesOrder {
  const SalesOrder({
    required this.name,
    required this.customer,
    required this.customerName,
    required this.transactionDate,
    required this.status,
    required this.items,
    this.deliveryDate,
    this.warehouse,
    this.customerPo,
    this.quotation,
    this.netTotal = 0,
    this.totalTaxes = 0,
    this.grandTotal = 0,
    this.perDelivered = 0,
    this.perBilled = 0,
    this.remarks,
  });

  factory SalesOrder.fromJson(Map<String, dynamic> json) => SalesOrder(
        name: json['name'] as String,
        customer: json['customer'] as String,
        customerName: json['customer_name'] as String,
        transactionDate: DateTime.parse(json['transaction_date'] as String),
        deliveryDate: _date(json['delivery_date']),
        warehouse: json['set_warehouse'] as String?,
        customerPo: json['customer_po'] as String?,
        quotation: json['quotation'] as String?,
        status: SalesOrderStatus.parse(json['status'] as String?),
        netTotal: _num(json['net_total']),
        totalTaxes: _num(json['total_taxes']),
        grandTotal: _num(json['grand_total']),
        perDelivered: _num(json['per_delivered']),
        perBilled: _num(json['per_billed']),
        remarks: json['remarks'] as String?,
        items: _list(json['items'], SalesOrderLine.fromJson),
      );

  final String name;
  final String customer;
  final String customerName;
  final DateTime transactionDate;
  final DateTime? deliveryDate;
  final String? warehouse;

  /// Riferimento dell'ordine del cliente ("vostro ordine n. 45").
  final String? customerPo;
  final String? quotation;
  final SalesOrderStatus status;
  final double netTotal;
  final double totalTaxes;
  final double grandTotal;
  final double perDelivered;
  final double perBilled;
  final String? remarks;
  final List<SalesOrderLine> items;

  /// Righe con ancora qualcosa da consegnare.
  List<SalesOrderLine> get pendingLines => [for (final i in items) if (i.pendingQty > 0) i];

  /// In ritardo: da consegnare con la data di consegna (dell'ordine o di una riga) passata.
  bool isLateOn(DateTime today) {
    if (!status.toShip) return false;
    final day = DateTime(today.year, today.month, today.day);
    return pendingLines.any((l) => (l.deliveryDate ?? deliveryDate)?.isBefore(day) ?? false);
  }
}

/// Trasporto del DDT: chi lo fa, colli e peso.
class Shipment {
  const Shipment({
    this.transportBy = 'Mittente',
    this.carrier,
    this.packages,
    this.grossWeight,
    this.goodsAppearance,
    this.remarks,
  });

  /// Mittente, Destinatario o Vettore.
  final String transportBy;
  final String? carrier;
  final int? packages;
  final double? grossWeight;
  final String? goodsAppearance;
  final String? remarks;

  Map<String, dynamic> toJson() => {
        'transport_by': transportBy,
        if ((carrier ?? '').trim().isNotEmpty) 'carrier': carrier!.trim(),
        'packages': ?packages,
        'gross_weight': ?grossWeight,
        if ((goodsAppearance ?? '').trim().isNotEmpty) 'goods_appearance': goodsAppearance!.trim(),
        if ((remarks ?? '').trim().isNotEmpty) 'remarks': remarks!.trim(),
      };
}

/// Quanto spedire di una riga d'ordine.
class ShipLine {
  const ShipLine({required this.itemCode, required this.qty, required this.orderLine, this.uom});

  final String itemCode;
  final double qty;
  final String? uom;

  /// La riga d'ordine ([SalesOrderLine.id]).
  final String orderLine;

  Map<String, dynamic> toJson() => {
        'item_code': itemCode,
        'qty': qty,
        'uom': ?uom,
        'so_detail': orderLine,
      };
}

/// Una riga dell'elenco DDT.
class DeliveryNoteSummary {
  const DeliveryNoteSummary({
    required this.name,
    required this.customer,
    required this.customerName,
    required this.postingDate,
    required this.status,
    this.transportReason,
    this.isReturn = false,
    this.grandTotal = 0,
    this.perBilled = 0,
    this.packages,
    this.orders,
  });

  factory DeliveryNoteSummary.fromJson(Map<String, dynamic> json) => DeliveryNoteSummary(
        name: json['name'] as String,
        customer: json['customer'] as String,
        customerName: json['customer_name'] as String,
        postingDate: DateTime.parse(json['posting_date'] as String),
        transportReason: json['transport_reason'] as String?,
        isReturn: json['is_return'] as bool? ?? false,
        status: DeliveryNoteStatus.parse(json['status'] as String?),
        grandTotal: _num(json['grand_total']),
        perBilled: _num(json['per_billed']),
        packages: (json['packages'] as num?)?.toInt(),
        orders: json['orders'] as String?,
      );

  final String name;
  final String customer;
  final String customerName;
  final DateTime postingDate;
  final String? transportReason;
  final bool isReturn;
  final DeliveryNoteStatus status;
  final double grandTotal;
  final double perBilled;
  final int? packages;

  /// Gli ordini evasi, separati da virgola.
  final String? orders;
}

/// Una riga di un DDT.
class DeliveryNoteLine {
  const DeliveryNoteLine({
    required this.itemCode,
    required this.itemName,
    required this.qty,
    required this.uom,
    this.amount = 0,
    this.salesOrder,
    this.batchDetail,
    this.serialNo,
    this.returnedQty = 0,
  });

  factory DeliveryNoteLine.fromJson(Map<String, dynamic> json) => DeliveryNoteLine(
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String? ?? json['item_code'] as String,
        qty: _num(json['qty']),
        uom: json['uom'] as String,
        amount: _num(json['amount']),
        salesOrder: json['sales_order'] as String?,
        batchDetail: json['batch_detail'] as String?,
        serialNo: json['serial_no'] as String?,
        returnedQty: _num(json['returned_qty']),
      );

  final String itemCode;
  final String itemName;
  final double qty;
  final String uom;
  final double amount;
  final String? salesOrder;

  /// Lotti usati, "L2=5;L1=1" (i primi a scadere escono per primi).
  final String? batchDetail;
  final String? serialNo;
  final double returnedQty;

  /// I lotti in chiaro: "L2 × 5, L1 × 1".
  String? get batches => batchDetail?.split(';').where((p) => p.contains('=')).map((p) {
        final parts = p.split('=');
        return '${parts[0]} × ${parts[1]}';
      }).join(', ');
}

/// Un DDT con trasporto e righe.
class DeliveryNote {
  const DeliveryNote({
    required this.name,
    required this.customer,
    required this.customerName,
    required this.postingDate,
    required this.status,
    required this.items,
    this.warehouse,
    this.transportReason,
    this.transportBy,
    this.carrier,
    this.packages,
    this.grossWeight,
    this.goodsAppearance,
    this.isReturn = false,
    this.returnAgainst,
    this.numbered = false,
    this.netTotal = 0,
    this.grandTotal = 0,
    this.stockEntry,
    this.remarks,
  });

  factory DeliveryNote.fromJson(Map<String, dynamic> json) => DeliveryNote(
        name: json['name'] as String,
        customer: json['customer'] as String,
        customerName: json['customer_name'] as String,
        postingDate: DateTime.parse(json['posting_date'] as String),
        warehouse: json['set_warehouse'] as String?,
        transportReason: json['transport_reason'] as String?,
        transportBy: json['transport_by'] as String?,
        carrier: json['carrier'] as String?,
        packages: (json['packages'] as num?)?.toInt(),
        grossWeight: _numOrNull(json['gross_weight']),
        goodsAppearance: json['goods_appearance'] as String?,
        isReturn: json['is_return'] as bool? ?? false,
        returnAgainst: json['return_against'] as String?,
        numbered: json['numbered'] as bool? ?? false,
        status: DeliveryNoteStatus.parse(json['status'] as String?),
        netTotal: _num(json['net_total']),
        grandTotal: _num(json['grand_total']),
        stockEntry: json['stock_entry'] as String?,
        remarks: json['remarks'] as String?,
        items: _list(json['items'], DeliveryNoteLine.fromJson),
      );

  final String name;
  final String customer;
  final String customerName;
  final DateTime postingDate;
  final String? warehouse;
  final String? transportReason;
  final String? transportBy;
  final String? carrier;
  final int? packages;
  final double? grossWeight;
  final String? goodsAppearance;
  final bool isReturn;
  final String? returnAgainst;

  /// Ha già il numero definitivo (DDT-2026-00001): le bozze hanno un nome provvisorio.
  final bool numbered;
  final DeliveryNoteStatus status;
  final double netTotal;
  final double grandTotal;
  final String? stockEntry;
  final String? remarks;
  final List<DeliveryNoteLine> items;
}
