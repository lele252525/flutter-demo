/// Modelli degli acquisti: fornitori, ordini ai fornitori, ricevimenti merce e proposte
/// d'ordine del gestionale (`/api/manage/erp/suppliers`, `/purchase-orders`, …).
///
/// Come per magazzino e produzione: classi di sola lettura con `fromJson` scritto a mano
/// (≈ DTO Java con il loro mapper).
library;

double _num(Object? value) => (value as num?)?.toDouble() ?? 0;

double? _numOrNull(Object? value) => (value as num?)?.toDouble();

DateTime? _date(Object? value) => value == null ? null : DateTime.parse(value as String);

List<T> _list<T>(Object? value, T Function(Map<String, dynamic>) map) =>
    [for (final e in (value as List<dynamic>? ?? const [])) map(e as Map<String, dynamic>)];

/// Stato di un ordine al fornitore.
enum PurchaseOrderStatus {
  draft('Draft'),
  toReceive('To Receive'),
  completed('Completed'),
  closed('Closed'),
  cancelled('Cancelled');

  const PurchaseOrderStatus(this.apiValue);

  final String apiValue;

  static PurchaseOrderStatus parse(String? value) =>
      PurchaseOrderStatus.values.firstWhere((s) => s.apiValue == value, orElse: () => PurchaseOrderStatus.draft);
}

/// Quali ordini mostrare nell'elenco.
enum PurchaseOrderFilter {
  /// Da ricevere (anche in parte).
  open('open'),

  /// Da ricevere con la consegna già passata.
  late('late'),
  draft('Draft'),
  all(null);

  const PurchaseOrderFilter(this.apiValue);

  final String? apiValue;
}

/// Una riga dell'elenco fornitori, con ordini aperti e debito.
class SupplierSummary {
  const SupplierSummary({
    required this.name,
    required this.supplierName,
    this.taxId,
    this.city,
    this.phone,
    this.email,
    this.disabled = false,
    this.openOrders = 0,
    this.outstanding = 0,
    this.overdue = 0,
  });

  factory SupplierSummary.fromJson(Map<String, dynamic> json) => SupplierSummary(
        name: json['name'] as String,
        supplierName: json['supplier_name'] as String,
        taxId: json['tax_id'] as String?,
        city: json['city'] as String?,
        phone: json['phone'] as String?,
        email: json['email'] as String?,
        disabled: json['disabled'] as bool? ?? false,
        openOrders: (json['open_orders'] as num?)?.toInt() ?? 0,
        outstanding: _num(json['outstanding']),
        overdue: _num(json['overdue']),
      );

  final String name;
  final String supplierName;
  final String? taxId;
  final String? city;
  final String? phone;
  final String? email;
  final bool disabled;
  final int openOrders;

  /// Da pagare (lo vede solo il titolare: per il commesso è 0).
  final double outstanding;
  final double overdue;
}

/// Scheda di un fornitore.
class Supplier {
  const Supplier({
    required this.name,
    required this.supplierName,
    required this.paymentTerms,
    this.taxId,
    this.fiscalCode,
    this.addressLine,
    this.pincode,
    this.city,
    this.province,
    this.email,
    this.phone,
    this.pec,
    this.contactPerson,
    this.leadTimeDays = 0,
    this.notes,
    this.disabled = false,
  });

  factory Supplier.fromJson(Map<String, dynamic> json) => Supplier(
        name: json['name'] as String,
        supplierName: json['supplier_name'] as String,
        paymentTerms: json['payment_terms'] as String? ?? '',
        taxId: json['tax_id'] as String?,
        fiscalCode: json['fiscal_code'] as String?,
        addressLine: json['address_line'] as String?,
        pincode: json['pincode'] as String?,
        city: json['city'] as String?,
        province: json['province'] as String?,
        email: json['email'] as String?,
        phone: json['phone'] as String?,
        pec: json['pec'] as String?,
        contactPerson: json['contact_person'] as String?,
        leadTimeDays: (json['lead_time_days'] as num?)?.toInt() ?? 0,
        notes: json['notes'] as String?,
        disabled: json['disabled'] as bool? ?? false,
      );

  final String name;
  final String supplierName;

  /// Già scritti per esteso dal gestionale: "30 gg data fattura fine mese".
  final String paymentTerms;
  final String? taxId;
  final String? fiscalCode;
  final String? addressLine;
  final String? pincode;
  final String? city;
  final String? province;
  final String? email;
  final String? phone;
  final String? pec;
  final String? contactPerson;
  final int leadTimeDays;
  final String? notes;
  final bool disabled;

  /// "20100 Milano (MI)".
  String get place => [
        ?pincode,
        ?city,
        if (province != null) '($province)',
      ].join(' ');
}

/// Un articolo del fornitore con le condizioni d'acquisto.
class ItemSupplier {
  const ItemSupplier({
    required this.itemCode,
    required this.itemName,
    required this.stockUom,
    required this.supplier,
    required this.supplierName,
    this.supplierPartNo,
    this.uom,
    this.price,
    this.minOrderQty = 0,
    this.leadTimeDays,
    this.isDefault = false,
    this.lastPurchaseRate,
    this.lastPurchaseDate,
  });

  factory ItemSupplier.fromJson(Map<String, dynamic> json) => ItemSupplier(
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String,
        stockUom: json['stock_uom'] as String,
        supplier: json['supplier'] as String,
        supplierName: json['supplier_name'] as String,
        supplierPartNo: json['supplier_part_no'] as String?,
        uom: json['uom'] as String?,
        price: _numOrNull(json['price']),
        minOrderQty: _num(json['min_order_qty']),
        leadTimeDays: (json['lead_time_days'] as num?)?.toInt(),
        isDefault: json['is_default'] as bool? ?? false,
        lastPurchaseRate: _numOrNull(json['last_purchase_rate']),
        lastPurchaseDate: _date(json['last_purchase_date']),
      );

  final String itemCode;
  final String itemName;
  final String stockUom;
  final String supplier;
  final String supplierName;
  final String? supplierPartNo;

  /// Unità d'acquisto (es. Conf); null = quella di magazzino.
  final String? uom;

  /// Prezzo concordato per [uom].
  final double? price;
  final double minOrderQty;
  final int? leadTimeDays;

  /// Fornitore abituale dell'articolo.
  final bool isDefault;

  /// Ultimo prezzo pagato, per unità di magazzino.
  final double? lastPurchaseRate;
  final DateTime? lastPurchaseDate;
}

/// Una riga dell'elenco ordini.
class PurchaseOrderSummary {
  const PurchaseOrderSummary({
    required this.name,
    required this.supplier,
    required this.supplierName,
    required this.transactionDate,
    required this.status,
    required this.grandTotal,
    this.scheduleDate,
    this.perReceived = 0,
    this.late = false,
    this.items = 0,
  });

  factory PurchaseOrderSummary.fromJson(Map<String, dynamic> json) => PurchaseOrderSummary(
        name: json['name'] as String,
        supplier: json['supplier'] as String,
        supplierName: json['supplier_name'] as String,
        transactionDate: _date(json['transaction_date'])!,
        scheduleDate: _date(json['schedule_date']),
        status: PurchaseOrderStatus.parse(json['status'] as String?),
        grandTotal: _num(json['grand_total']),
        perReceived: _num(json['per_received']),
        late: json['late'] as bool? ?? false,
        items: (json['items'] as num?)?.toInt() ?? 0,
      );

  final String name;
  final String supplier;
  final String supplierName;
  final DateTime transactionDate;
  final DateTime? scheduleDate;
  final PurchaseOrderStatus status;
  final double grandTotal;

  /// Percentuale ricevuta (0–100).
  final double perReceived;

  /// Da ricevere con la consegna prevista già passata.
  final bool late;

  /// Numero di righe.
  final int items;
}

/// Ordine al fornitore con le righe.
class PurchaseOrder {
  const PurchaseOrder({
    required this.name,
    required this.supplier,
    required this.supplierName,
    required this.transactionDate,
    required this.status,
    required this.items,
    this.scheduleDate,
    this.warehouse,
    this.supplierReference,
    this.netTotal = 0,
    this.totalTaxes = 0,
    this.grandTotal = 0,
    this.perReceived = 0,
    this.remarks,
  });

  factory PurchaseOrder.fromJson(Map<String, dynamic> json) => PurchaseOrder(
        name: json['name'] as String,
        supplier: json['supplier'] as String,
        supplierName: json['supplier_name'] as String,
        transactionDate: _date(json['transaction_date'])!,
        scheduleDate: _date(json['schedule_date']),
        status: PurchaseOrderStatus.parse(json['status'] as String?),
        warehouse: json['set_warehouse'] as String?,
        supplierReference: json['supplier_reference'] as String?,
        netTotal: _num(json['net_total']),
        totalTaxes: _num(json['total_taxes']),
        grandTotal: _num(json['grand_total']),
        perReceived: _num(json['per_received']),
        remarks: json['remarks'] as String?,
        items: _list(json['items'], PurchaseOrderLine.fromJson),
      );

  final String name;
  final String supplier;
  final String supplierName;
  final DateTime transactionDate;
  final DateTime? scheduleDate;
  final PurchaseOrderStatus status;
  final String? warehouse;
  final String? supplierReference;
  final double netTotal;
  final double totalTaxes;
  final double grandTotal;
  final double perReceived;
  final String? remarks;
  final List<PurchaseOrderLine> items;

  /// Si può ancora ricevere merce.
  bool get isOpen => status == PurchaseOrderStatus.toReceive;

  /// Le righe con qualcosa ancora da ricevere.
  List<PurchaseOrderLine> get pendingLines => [for (final i in items) if (i.pendingQty > 0) i];

  bool isLateOn(DateTime today) =>
      isOpen && scheduleDate != null && scheduleDate!.isBefore(DateTime(today.year, today.month, today.day));
}

/// Riga d'ordine: quantità e prezzi nell'unità della riga (es. Conf).
class PurchaseOrderLine {
  const PurchaseOrderLine({
    required this.id,
    required this.itemCode,
    required this.itemName,
    required this.qty,
    required this.uom,
    required this.stockUom,
    required this.rate,
    this.supplierPartNo,
    this.conversionFactor = 1,
    this.stockQty = 0,
    this.discountPct = 0,
    this.amount = 0,
    this.vatRate = 0,
    this.scheduleDate,
    this.warehouse,
    this.receivedQty = 0,
    double? pendingQty,
    double? netRate,
  })  : pendingQty = pendingQty ?? (qty - receivedQty < 0 ? 0 : qty - receivedQty),
        netRate = netRate ?? rate * (1 - discountPct / 100);

  factory PurchaseOrderLine.fromJson(Map<String, dynamic> json) => PurchaseOrderLine(
        id: json['name'] as String,
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String,
        supplierPartNo: json['supplier_part_no'] as String?,
        qty: _num(json['qty']),
        uom: json['uom'] as String,
        stockUom: json['stock_uom'] as String,
        conversionFactor: _numOrNull(json['conversion_factor']) ?? 1,
        stockQty: _num(json['stock_qty']),
        rate: _num(json['rate']),
        discountPct: _num(json['discount_pct']),
        amount: _num(json['amount']),
        vatRate: _num(json['vat_rate']),
        scheduleDate: _date(json['schedule_date']),
        warehouse: json['warehouse'] as String?,
        receivedQty: _num(json['received_qty']),
        pendingQty: _numOrNull(json['pending_qty']),
        netRate: _numOrNull(json['net_rate']),
      );

  /// Identificativo della riga (serve al ricevimento per evaderla).
  final String id;
  final String itemCode;
  final String itemName;
  final String? supplierPartNo;
  final double qty;
  final String uom;
  final String stockUom;
  final double conversionFactor;
  final double stockQty;
  final double rate;
  final double discountPct;
  final double amount;
  final double vatRate;
  final DateTime? scheduleDate;
  final String? warehouse;

  /// Già ricevuto (al netto dei resi), nell'unità della riga.
  final double receivedQty;

  /// Ancora da ricevere.
  final double pendingQty;

  /// Prezzo con lo sconto: è il costo che la merce avrà in magazzino.
  final double netRate;
}

/// Una riga del ricevimento da mandare al gestionale.
class ReceiptLine {
  const ReceiptLine({
    required this.itemCode,
    required this.qty,
    this.uom,
    this.rate,
    this.orderLine,
    this.warehouse,
    this.batchNo,
    this.expiryDate,
  });

  final String itemCode;

  /// Lotto (per gli articoli a lotti) e la sua scadenza.
  final String? batchNo;
  final DateTime? expiryDate;

  /// Quantità arrivata nell'unità [uom] (null = quella d'acquisto).
  final double qty;
  final String? uom;
  final double? rate;

  /// La riga d'ordine che evade.
  final String? orderLine;
  final String? warehouse;

  Map<String, dynamic> toJson() => {
        'item_code': itemCode,
        'qty': qty,
        'uom': ?uom,
        'rate': ?rate,
        'purchase_order_item': ?orderLine,
        'warehouse': ?warehouse,
        if (batchNo case final batch? when batch.trim().isNotEmpty) 'batch_no': batch.trim(),
        if (expiryDate case final d?)
          'expiry_date': '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}'
              '-${d.day.toString().padLeft(2, '0')}',
      };
}

/// Il ricevimento registrato.
class GoodsReceipt {
  const GoodsReceipt({required this.name, required this.status, this.stockEntry, this.totalQty = 0, this.netTotal = 0});

  factory GoodsReceipt.fromJson(Map<String, dynamic> json) => GoodsReceipt(
        name: json['name'] as String,
        status: json['status'] as String,
        stockEntry: json['stock_entry'] as String?,
        totalQty: _num(json['total_qty']),
        netTotal: _num(json['net_total']),
      );

  final String name;
  final String status;

  /// Il carico di magazzino che ha generato.
  final String? stockEntry;
  final double totalQty;
  final double netTotal;
}

/// Proposta d'ordine: cosa comprare, da chi, in che confezione e a che prezzo.
class PurchaseProposal {
  const PurchaseProposal({
    required this.itemCode,
    required this.itemName,
    required this.warehouse,
    required this.stockUom,
    required this.uom,
    required this.qty,
    this.actualQty = 0,
    this.projectedQty = 0,
    this.reorderLevel = 0,
    this.neededStockQty = 0,
    this.supplier,
    this.supplierName,
    this.conversionFactor = 1,
    this.rate = 0,
    this.amount = 0,
    this.leadTimeDays = 0,
    this.priceSource,
  });

  factory PurchaseProposal.fromJson(Map<String, dynamic> json) => PurchaseProposal(
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String,
        warehouse: json['warehouse'] as String,
        stockUom: json['stock_uom'] as String,
        actualQty: _num(json['actual_qty']),
        projectedQty: _num(json['projected_qty']),
        reorderLevel: _num(json['reorder_level']),
        neededStockQty: _num(json['needed_stock_qty']),
        supplier: json['supplier'] as String?,
        supplierName: json['supplier_name'] as String?,
        uom: json['uom'] as String,
        conversionFactor: _numOrNull(json['conversion_factor']) ?? 1,
        qty: _num(json['qty']),
        rate: _num(json['rate']),
        amount: _num(json['amount']),
        leadTimeDays: (json['lead_time_days'] as num?)?.toInt() ?? 0,
        priceSource: json['price_source'] as String?,
      );

  final String itemCode;
  final String itemName;
  final String warehouse;
  final String stockUom;
  final double actualQty;

  /// Giacenza prevista: c'è + in arrivo − impegnato.
  final double projectedQty;
  final double reorderLevel;

  /// Quanto manca, in unità di magazzino.
  final double neededStockQty;

  /// Fornitore abituale (null = nessuno: va scelto dal gestionale).
  final String? supplier;
  final String? supplierName;

  /// Unità d'acquisto e quantità proposta, già arrotondata a confezioni intere.
  final String uom;
  final double conversionFactor;
  final double qty;
  final double rate;
  final double amount;
  final int leadTimeDays;
  final String? priceSource;

  Map<String, dynamic> toChoiceJson({double? qty}) => {
        'item_code': itemCode,
        'warehouse': warehouse,
        'supplier': supplier,
        'qty': qty ?? this.qty,
        'uom': uom,
      };
}
