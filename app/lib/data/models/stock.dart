/// Modelli del magazzino: arrivano dal gestionale del backend (`/api/manage/erp`).
///
/// Sono classi semplici con un costruttore `fromJson` scritto a mano
/// (≈ un DTO Java con il suo mapper): i dati si leggono soltanto, quindi
/// non serve generare `copyWith` e uguaglianza con freezed.
library;

double _num(Object? value) => (value as num?)?.toDouble() ?? 0;

DateTime? _date(Object? value) => value == null ? null : DateTime.parse(value as String);

/// Filtri dell'elenco articoli (parametro `filter` dell'API).
enum StockFilter {
  all('ALL'),
  belowReorder('BELOW_REORDER'),
  expiring('EXPIRING'),
  templates('TEMPLATES');

  const StockFilter(this.apiValue);

  final String apiValue;
}

/// Una riga dell'elenco articoli, con la giacenza totale in tutti i magazzini.
class StockItem {
  const StockItem({
    required this.code,
    required this.name,
    required this.group,
    required this.stockUom,
    required this.quantity,
    required this.stockValue,
    required this.price,
    this.isStockItem = true,
    this.disabled = false,
    this.hasBatch = false,
    this.hasSerial = false,
    this.isTemplate = false,
    this.variantOf,
    this.variantCount = 0,
    this.belowReorder = false,
    this.nextExpiry,
  });

  factory StockItem.fromJson(Map<String, dynamic> json) => StockItem(
        code: json['item_code'] as String,
        name: json['item_name'] as String,
        group: json['item_group'] as String? ?? '',
        stockUom: json['stock_uom'] as String,
        quantity: _num(json['actual_qty']),
        stockValue: _num(json['stock_value']),
        price: _num(json['standard_rate']),
        isStockItem: json['is_stock_item'] as bool? ?? true,
        disabled: json['disabled'] as bool? ?? false,
        hasBatch: json['has_batch_no'] as bool? ?? false,
        hasSerial: json['has_serial_no'] as bool? ?? false,
        isTemplate: json['has_variants'] as bool? ?? false,
        variantOf: json['variant_of'] as String?,
        variantCount: (json['variant_count'] as num?)?.toInt() ?? 0,
        belowReorder: json['below_reorder'] as bool? ?? false,
        nextExpiry: _date(json['next_expiry']),
      );

  final String code;
  final String name;
  final String group;

  /// Unità di magazzino, es. "Pz".
  final String stockUom;

  /// Giacenza totale nell'unità di magazzino.
  final double quantity;

  /// Valore al costo della merce in giacenza.
  final double stockValue;

  /// Prezzo di vendita.
  final double price;

  /// false per i servizi: non hanno giacenza.
  final bool isStockItem;
  final bool disabled;

  /// Gestito a lotti / con numeri di serie.
  final bool hasBatch;
  final bool hasSerial;

  /// Modello con varianti (es. una maglia in più taglie): non ha giacenza sua,
  /// [quantity] è la somma delle varianti.
  final bool isTemplate;

  /// Codice del modello, se è una variante.
  final String? variantOf;
  final int variantCount;

  /// Sotto il livello di riordino o la scorta di sicurezza.
  final bool belowReorder;

  /// Scadenza del primo lotto che scade (con merce).
  final DateTime? nextExpiry;

  bool get isOutOfStock => isStockItem && quantity <= 0;
}

/// Un lotto con la sua giacenza in un magazzino.
class BatchStock {
  const BatchStock({
    required this.batchNo,
    required this.itemCode,
    required this.itemName,
    required this.warehouse,
    required this.quantity,
    required this.stockUom,
    this.expiryDate,
    this.daysToExpiry,
  });

  factory BatchStock.fromJson(Map<String, dynamic> json) => BatchStock(
        batchNo: json['batch_no'] as String,
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String,
        warehouse: json['warehouse'] as String? ?? '',
        quantity: _num(json['qty']),
        stockUom: json['stock_uom'] as String? ?? '',
        expiryDate: _date(json['expiry_date']),
        daysToExpiry: (json['days_to_expiry'] as num?)?.toInt(),
      );

  final String batchNo;
  final String itemCode;
  final String itemName;
  final String warehouse;
  final double quantity;
  final String stockUom;
  final DateTime? expiryDate;

  /// Giorni alla scadenza: negativo = già scaduto.
  final int? daysToExpiry;

  bool get expired => (daysToExpiry ?? 0) < 0;
}

/// Scheda completa di un articolo.
class ItemDetail {
  const ItemDetail({
    required this.code,
    required this.name,
    required this.group,
    required this.stockUom,
    required this.price,
    required this.cost,
    this.brand,
    this.description,
    this.isStockItem = true,
    this.disabled = false,
    this.barcodes = const [],
    this.packs = const [],
    this.stock = const [],
    this.prices = const [],
    this.hasBatch = false,
    this.hasExpiry = false,
    this.autoBatch = false,
    this.hasSerial = false,
    this.autoSerial = false,
    this.isTemplate = false,
    this.variantOf,
    this.templateName,
    this.attributes = const [],
    this.batches = const [],
    this.serialNos = const [],
    this.variants = const [],
    this.safetyStock = 0,
    this.leadTimeDays = 0,
  });

  factory ItemDetail.fromJson(Map<String, dynamic> json) {
    final item = json['item'] as Map<String, dynamic>;
    final stockUom = item['stock_uom'] as String;
    return ItemDetail(
      code: item['item_code'] as String,
      name: item['item_name'] as String,
      group: item['item_group'] as String? ?? '',
      stockUom: stockUom,
      brand: item['brand'] as String?,
      description: item['description'] as String?,
      price: _num(item['standard_rate']),
      cost: _num(item['valuation_rate']),
      isStockItem: item['is_stock_item'] as bool? ?? true,
      disabled: item['disabled'] as bool? ?? false,
      barcodes: [
        for (final b in item['barcodes'] as List? ?? const [])
          (code: b['barcode'] as String, uom: b['uom'] as String? ?? stockUom),
      ],
      packs: [
        for (final u in item['uoms'] as List? ?? const [])
          if (u['uom'] != stockUom) (uom: u['uom'] as String, factor: _num(u['conversion_factor'])),
      ],
      stock: [
        for (final s in json['stock'] as List? ?? const [])
          WarehouseStock(
            warehouse: s['warehouse'] as String,
            quantity: _num(s['actual_qty']),
            unitCost: _num(s['valuation_rate']),
            value: _num(s['stock_value']),
            reserved: _num(s['reserved_qty']) + _num(s['reserved_qty_for_production']),
            ordered: _num(s['ordered_qty']) + _num(s['planned_qty']),
            projected: s.containsKey('projected_qty') ? _num(s['projected_qty']) : null,
            reorderLevel: (s['reorder_level'] as num?)?.toDouble(),
          ),
      ],
      prices: [
        for (final p in json['prices'] as List? ?? const [])
          (
            priceList: p['price_list'] as String,
            uom: p['uom'] as String? ?? stockUom,
            price: _num(p['price_list_rate']),
            selling: p['selling'] as bool? ?? false,
          ),
      ],
      hasBatch: item['has_batch_no'] as bool? ?? false,
      hasExpiry: item['has_expiry_date'] as bool? ?? false,
      autoBatch: item['create_new_batch'] as bool? ?? false,
      hasSerial: item['has_serial_no'] as bool? ?? false,
      autoSerial: (item['serial_no_series'] as String? ?? '').isNotEmpty,
      isTemplate: item['has_variants'] as bool? ?? false,
      variantOf: item['variant_of'] as String?,
      templateName: json['template_name'] as String?,
      attributes: [
        for (final a in item['attributes'] as List? ?? const [])
          (attribute: a['attribute'] as String, value: a['attribute_value'] as String?),
      ],
      batches: [for (final b in json['batches'] as List? ?? const []) BatchStock.fromJson(b as Map<String, dynamic>)],
      serialNos: [
        for (final s in json['serial_nos'] as List? ?? const [])
          (serial: s['name'] as String, warehouse: s['warehouse'] as String?),
      ],
      variants: [for (final v in json['variants'] as List? ?? const []) StockItem.fromJson(v as Map<String, dynamic>)],
      safetyStock: _num(item['safety_stock']),
      leadTimeDays: (item['lead_time_days'] as num?)?.toInt() ?? 0,
    );
  }

  final String code;
  final String name;
  final String group;
  final String stockUom;
  final String? brand;
  final String? description;

  /// Prezzo di vendita.
  final double price;

  /// Costo d'acquisto di riferimento (usato quando un carico non ha il costo).
  final double cost;

  final bool isStockItem;
  final bool disabled;

  /// Codici a barre; [uom] dice la confezione che rappresentano (es. "Conf").
  final List<({String code, String uom})> barcodes;

  /// Confezioni: 1 [uom] = [factor] unità di magazzino.
  final List<({String uom, double factor})> packs;

  /// Giacenza per magazzino.
  final List<WarehouseStock> stock;

  final List<({String priceList, String uom, double price, bool selling})> prices;

  /// A lotti; con scadenza; lotto creato da solo a ogni carico.
  final bool hasBatch;
  final bool hasExpiry;
  final bool autoBatch;

  /// Con numeri di serie; [autoSerial] = si numerano da soli se non si scrivono.
  final bool hasSerial;
  final bool autoSerial;

  /// Modello con varianti: non si carica, si caricano le [variants].
  final bool isTemplate;
  final String? variantOf;
  final String? templateName;

  /// Attributi: per il modello solo i nomi (Taglia, Colore), per la variante anche il valore.
  final List<({String attribute, String? value})> attributes;

  /// Lotti con merce.
  final List<BatchStock> batches;

  /// Numeri di serie dei pezzi in magazzino.
  final List<({String serial, String? warehouse})> serialNos;

  final List<StockItem> variants;
  final double safetyStock;
  final int leadTimeDays;

  double get totalQuantity =>
      isTemplate ? variants.fold(0, (sum, v) => sum + v.quantity) : stock.fold(0, (sum, s) => sum + s.quantity);

  double get totalValue =>
      isTemplate ? variants.fold(0, (sum, v) => sum + v.stockValue) : stock.fold(0, (sum, s) => sum + s.value);

  /// Unità che si possono usare in un movimento: quella di magazzino e le confezioni.
  List<String> get units => [stockUom, for (final p in packs) p.uom];

  /// La confezione che corrisponde a un codice a barre (o l'unità di magazzino).
  String unitOfBarcode(String barcode) =>
      barcodes.where((b) => b.code == barcode).firstOrNull?.uom ?? stockUom;
}

/// Giacenza di un articolo in un magazzino.
class WarehouseStock {
  const WarehouseStock({
    required this.warehouse,
    required this.quantity,
    required this.unitCost,
    required this.value,
    this.reserved = 0,
    this.ordered = 0,
    this.projected,
    this.reorderLevel,
  });

  final String warehouse;
  final double quantity;

  /// Costo unitario attuale (FIFO, LIFO o medio, secondo l'articolo).
  final double unitCost;
  final double value;

  /// Già promesso (ordini dei clienti, produzione) e in arrivo (ordini ai fornitori).
  final double reserved;
  final double ordered;

  /// Quanto resterà: quantità + in arrivo − promesso. null = come [quantity].
  final double? projected;

  /// Sotto questo livello si propone di riordinare.
  final double? reorderLevel;

  double get projectedQuantity => projected ?? quantity;

  bool get belowReorder => reorderLevel != null && projectedQuantity < reorderLevel!;
}

/// Un magazzino in cui si può caricare o scaricare merce.
class Warehouse {
  const Warehouse(this.name);

  final String name;

  @override
  bool operator ==(Object other) => other is Warehouse && other.name == name;

  @override
  int get hashCode => name.hashCode;
}

/// Una riga del registro di magazzino: un'entrata o un'uscita.
class StockMovement {
  const StockMovement({
    required this.date,
    required this.warehouse,
    required this.quantity,
    required this.balance,
    required this.document,
    required this.isStocktake,
  });

  factory StockMovement.fromJson(Map<String, dynamic> json) {
    final time = (json['posting_time'] as String? ?? '00:00:00').split(':');
    final day = DateTime.parse(json['posting_date'] as String);
    return StockMovement(
      date: DateTime(day.year, day.month, day.day, int.parse(time[0]), int.parse(time[1])),
      warehouse: json['warehouse'] as String,
      quantity: _num(json['actual_qty']),
      balance: _num(json['qty_after_transaction']),
      document: json['voucher_no'] as String,
      isStocktake: json['voucher_type'] == 'Stock Reconciliation',
    );
  }

  final DateTime date;
  final String warehouse;

  /// + entrata, − uscita, 0 inventario.
  final double quantity;

  /// Giacenza dopo il movimento.
  final double balance;

  /// Numero del documento, es. MAT-STE-2026-00001.
  final String document;

  final bool isStocktake;
}

/// Una riga del carico che si sta preparando nell'app.
class ReceiptLine {
  const ReceiptLine({
    required this.id,
    required this.itemCode,
    required this.itemName,
    required this.uom,
    required this.units,
    this.quantity = 1,
    this.unitCost,
    this.hasBatch = false,
    this.hasExpiry = false,
    this.autoBatch = false,
    this.hasSerial = false,
    this.autoSerial = false,
    this.batchNo,
    this.expiryDate,
    this.serials = const [],
  });

  /// Identifica la riga nello schermo (lo stesso articolo può stare su più righe, un lotto per riga).
  final int id;
  final String itemCode;
  final String itemName;

  /// Unità della riga: quella di magazzino o una confezione.
  final String uom;

  /// Unità possibili per questo articolo.
  final List<String> units;

  final double quantity;

  /// Costo unitario; null = lo decide il gestionale (ultimo costo d'acquisto).
  final double? unitCost;

  /// Come si traccia l'articolo (dalla sua scheda).
  final bool hasBatch;
  final bool hasExpiry;
  final bool autoBatch;
  final bool hasSerial;
  final bool autoSerial;

  /// Lotto: nuovo o già esistente; vuoto = automatico (se l'articolo lo prevede).
  final String? batchNo;

  /// Scadenza del lotto nuovo.
  final DateTime? expiryDate;

  /// Numeri di serie dei pezzi: tanti quanti la quantità.
  final List<String> serials;

  ReceiptLine copyWith({
    String? uom,
    double? quantity,
    double? Function()? unitCost,
    String? Function()? batchNo,
    DateTime? Function()? expiryDate,
    List<String>? serials,
  }) =>
      ReceiptLine(
        id: id,
        itemCode: itemCode,
        itemName: itemName,
        uom: uom ?? this.uom,
        units: units,
        quantity: quantity ?? this.quantity,
        unitCost: unitCost != null ? unitCost() : this.unitCost,
        hasBatch: hasBatch,
        hasExpiry: hasExpiry,
        autoBatch: autoBatch,
        hasSerial: hasSerial,
        autoSerial: autoSerial,
        batchNo: batchNo != null ? batchNo() : this.batchNo,
        expiryDate: expiryDate != null ? expiryDate() : this.expiryDate,
        serials: serials ?? this.serials,
      );

  Map<String, dynamic> toJson() => {
        'item_code': itemCode,
        'qty': quantity,
        'uom': uom,
        if (unitCost != null) 'basic_rate': unitCost,
        if (batchNo case final batch? when batch.trim().isNotEmpty) 'batch_no': batch.trim(),
        if (expiryDate case final expiry?)
          'expiry_date': '${expiry.year.toString().padLeft(4, '0')}-${expiry.month.toString().padLeft(2, '0')}'
              '-${expiry.day.toString().padLeft(2, '0')}',
        if (serials.isNotEmpty) 'serial_no': serials.join('\n'),
      };
}

/// Il carico registrato: numero del documento e valore.
typedef ReceiptResult = ({String number, double total});
