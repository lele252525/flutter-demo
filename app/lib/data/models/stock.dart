/// Modelli del magazzino: arrivano dal gestionale del backend (`/api/manage/erp`).
///
/// Sono classi semplici con un costruttore `fromJson` scritto a mano
/// (≈ un DTO Java con il suo mapper): i dati si leggono soltanto, quindi
/// non serve generare `copyWith` e uguaglianza con freezed.
library;

double _num(Object? value) => (value as num?)?.toDouble() ?? 0;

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

  bool get isOutOfStock => isStockItem && quantity <= 0;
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

  double get totalQuantity => stock.fold(0, (sum, s) => sum + s.quantity);

  double get totalValue => stock.fold(0, (sum, s) => sum + s.value);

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
  });

  final String warehouse;
  final double quantity;

  /// Costo unitario attuale (FIFO, LIFO o medio, secondo l'articolo).
  final double unitCost;
  final double value;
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
    required this.itemCode,
    required this.itemName,
    required this.uom,
    required this.units,
    this.quantity = 1,
    this.unitCost,
  });

  final String itemCode;
  final String itemName;

  /// Unità della riga: quella di magazzino o una confezione.
  final String uom;

  /// Unità possibili per questo articolo.
  final List<String> units;

  final double quantity;

  /// Costo unitario; null = lo decide il gestionale (ultimo costo d'acquisto).
  final double? unitCost;

  ReceiptLine copyWith({String? uom, double? quantity, double? Function()? unitCost}) => ReceiptLine(
        itemCode: itemCode,
        itemName: itemName,
        uom: uom ?? this.uom,
        units: units,
        quantity: quantity ?? this.quantity,
        unitCost: unitCost != null ? unitCost() : this.unitCost,
      );

  Map<String, dynamic> toJson() => {
        'item_code': itemCode,
        'qty': quantity,
        'uom': uom,
        if (unitCost != null) 'basic_rate': unitCost,
      };
}

/// Il carico registrato: numero del documento e valore.
typedef ReceiptResult = ({String number, double total});
