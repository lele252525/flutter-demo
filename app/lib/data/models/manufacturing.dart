/// Modelli della produzione: distinte base e ordini di produzione del gestionale
/// (`/api/manage/erp/boms`, `/api/manage/erp/work-orders`).
///
/// Come per il magazzino: classi di sola lettura con `fromJson` scritto a mano
/// (≈ DTO Java con il loro mapper).
library;

double _num(Object? value) => (value as num?)?.toDouble() ?? 0;

DateTime? _date(Object? value) => value == null ? null : DateTime.parse(value as String);

List<T> _list<T>(Object? value, T Function(Map<String, dynamic>) map) =>
    [for (final e in (value as List<dynamic>? ?? const [])) map(e as Map<String, dynamic>)];

/// Stato di una distinta: si produce solo da quella rilasciata.
enum BomStatus {
  draft('Draft'),
  released('Released'),
  obsolete('Obsolete');

  const BomStatus(this.apiValue);

  final String apiValue;

  static BomStatus parse(String? value) =>
      BomStatus.values.firstWhere((s) => s.apiValue == value, orElse: () => BomStatus.draft);
}

/// Stato di un ordine di produzione.
enum WorkOrderStatus {
  draft('Draft'),
  completed('Completed'),
  reversed('Reversed');

  const WorkOrderStatus(this.apiValue);

  final String apiValue;

  static WorkOrderStatus parse(String? value) =>
      WorkOrderStatus.values.firstWhere((s) => s.apiValue == value, orElse: () => WorkOrderStatus.draft);
}

/// Una riga dell'elenco distinte.
class BomSummary {
  const BomSummary({
    required this.name,
    required this.item,
    required this.itemName,
    required this.version,
    required this.status,
    required this.quantity,
    required this.components,
    required this.operations,
    this.category,
    this.description,
    this.configurable = false,
    this.planning = false,
  });

  factory BomSummary.fromJson(Map<String, dynamic> json) => BomSummary(
        name: json['name'] as String,
        item: json['item'] as String,
        itemName: json['item_name'] as String,
        version: (json['version'] as num).toInt(),
        status: BomStatus.parse(json['status'] as String?),
        quantity: _num(json['quantity']),
        components: (json['components'] as num?)?.toInt() ?? 0,
        operations: (json['operations'] as num?)?.toInt() ?? 0,
        category: json['category'] as String?,
        description: json['description'] as String?,
        configurable: json['configurable'] as bool? ?? false,
        planning: json['planning'] as bool? ?? false,
      );

  final String name;
  final String item;
  final String itemName;
  final int version;
  final BomStatus status;

  /// Lotto standard.
  final double quantity;
  final int components;
  final int operations;

  /// Percorso della categoria ("Materie prime › Legno"), null se senza categoria.
  final String? category;
  final String? description;
  final bool configurable;

  /// Codice fittizio (famiglia): si pianifica ma non si produce.
  final bool planning;
}

/// Componente della distinta.
class BomRow {
  const BomRow({
    required this.itemCode,
    required this.itemName,
    required this.stockUom,
    required this.qty,
    required this.uom,
    this.scrapPct = 0,
    this.variantGroup,
    this.isOptional = false,
    this.isDefault = false,
    this.parameter,
  });

  factory BomRow.fromJson(Map<String, dynamic> json) => BomRow(
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String? ?? json['item_code'] as String,
        stockUom: json['stock_uom'] as String? ?? '',
        qty: _num(json['qty']),
        uom: json['uom'] as String? ?? json['stock_uom'] as String? ?? '',
        scrapPct: _num(json['scrap_pct']),
        variantGroup: json['variant_group'] as String?,
        isOptional: json['is_optional'] as bool? ?? false,
        isDefault: json['is_default'] as bool? ?? false,
        parameter: json['parameter'] as String?,
      );

  final String itemCode;
  final String itemName;
  final String stockUom;
  final double qty;
  final String uom;
  final double scrapPct;
  final String? variantGroup;
  final bool isOptional;
  final bool isDefault;
  final String? parameter;

  /// Entra sempre: non è un'alternativa non predefinita né un accessorio facoltativo.
  bool get always => variantGroup == null && !isOptional;
}

/// Fase di lavoro.
class BomOperation {
  const BomOperation({
    required this.workstation,
    required this.setupTime,
    required this.timePerUnit,
    this.description,
  });

  factory BomOperation.fromJson(Map<String, dynamic> json) => BomOperation(
        workstation: json['workstation_name'] as String? ?? json['workstation'] as String,
        setupTime: _num(json['setup_time']),
        timePerUnit: _num(json['time_per_unit']),
        description: json['description'] as String?,
      );

  final String workstation;

  /// Minuti di attrezzaggio per lotto.
  final double setupTime;

  /// Minuti per pezzo.
  final double timePerUnit;
  final String? description;
}

/// Scheda della distinta, con il costo standard al pezzo.
class BomDetail {
  const BomDetail({
    required this.name,
    required this.item,
    required this.itemName,
    required this.stockUom,
    required this.version,
    required this.status,
    required this.quantity,
    required this.rows,
    required this.operations,
    required this.standardCost,
    required this.materialCostPerUnit,
    required this.labourCostPerUnit,
    required this.minutesPerUnit,
    this.cumulativeLeadTime = 0,
    this.configurable = false,
    this.description,
  });

  factory BomDetail.fromJson(Map<String, dynamic> json) {
    final bom = json['bom'] as Map<String, dynamic>;
    return BomDetail(
      name: bom['name'] as String,
      item: bom['item'] as String,
      itemName: bom['item_name'] as String,
      stockUom: bom['stock_uom'] as String? ?? '',
      version: (bom['version'] as num).toInt(),
      status: BomStatus.parse(bom['status'] as String?),
      quantity: _num(bom['quantity']),
      description: bom['description'] as String?,
      rows: _list(bom['items'], BomRow.fromJson),
      operations: _list(bom['operations'], BomOperation.fromJson),
      configurable: json['configurable'] as bool? ?? false,
      standardCost: _num(json['standard_cost']),
      materialCostPerUnit: _num(json['material_cost_per_unit']),
      labourCostPerUnit: _num(json['labour_cost_per_unit']),
      minutesPerUnit: _num(json['minutes_per_unit']),
      cumulativeLeadTime: (json['cumulative_lead_time'] as num?)?.toInt() ?? 0,
    );
  }

  final String name;
  final String item;
  final String itemName;
  final String stockUom;
  final int version;
  final BomStatus status;
  final double quantity;
  final String? description;
  final List<BomRow> rows;
  final List<BomOperation> operations;
  final bool configurable;
  final double standardCost;
  final double materialCostPerUnit;
  final double labourCostPerUnit;
  final double minutesPerUnit;

  /// Giorni dall'ordine dei materiali al prodotto finito.
  final int cumulativeLeadTime;

  bool get canProduce => status == BomStatus.released;
}

/// Costo dei materiali per macrocategoria.
class CategoryCost {
  const CategoryCost({required this.description, required this.cost, required this.percent, this.materials = 0});

  factory CategoryCost.fromJson(Map<String, dynamic> json) => CategoryCost(
        description: json['description'] as String,
        cost: _num(json['cost']),
        percent: _num(json['percent']),
        materials: (json['materials'] as num?)?.toInt() ?? 0,
      );

  final String description;
  final double cost;
  final double percent;
  final int materials;
}

/// Costi su una quantità: materiali, lavorazioni e divisione per categoria.
class BomCosts {
  const BomCosts({
    required this.quantity,
    required this.materialCost,
    required this.labourCost,
    required this.totalCost,
    required this.unitCost,
    this.byCategory = const [],
  });

  factory BomCosts.fromJson(Map<String, dynamic> json) => BomCosts(
        quantity: _num(json['quantity']),
        materialCost: _num(json['material_cost']),
        labourCost: _num(json['labour_cost']),
        totalCost: _num(json['total_cost']),
        unitCost: _num(json['unit_cost']),
        byCategory: _list(json['by_category'], CategoryCost.fromJson),
      );

  final double quantity;
  final double materialCost;
  final double labourCost;
  final double totalCost;
  final double unitCost;
  final List<CategoryCost> byCategory;
}

/// Un componente da prelevare e quanto ce n'è.
class Requirement {
  const Requirement({
    required this.itemCode,
    required this.itemName,
    required this.stockUom,
    required this.required,
    required this.stock,
    required this.reserved,
    required this.shortage,
  });

  factory Requirement.fromJson(Map<String, dynamic> json) => Requirement(
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String,
        stockUom: json['stock_uom'] as String? ?? '',
        required: _num(json['required']),
        stock: _num(json['stock']),
        reserved: _num(json['reserved']),
        shortage: _num(json['shortage']),
      );

  final String itemCode;
  final String itemName;
  final String stockUom;
  final double required;
  final double stock;

  /// Già impegnato da altri ordini.
  final double reserved;

  /// Quanto manca (0 = c'è tutto).
  final double shortage;
}

/// Fabbisogni per produrre una quantità.
class Requirements {
  const Requirements({required this.quantity, required this.components, required this.producible});

  factory Requirements.fromJson(Map<String, dynamic> json) => Requirements(
        quantity: _num(json['quantity']),
        components: _list(json['components'], Requirement.fromJson),
        producible: json['producible'] as bool? ?? false,
      );

  final double quantity;
  final List<Requirement> components;
  final bool producible;
}

/// Una riga dell'elenco ordini di produzione.
class WorkOrderSummary {
  const WorkOrderSummary({
    required this.name,
    required this.postingDate,
    required this.item,
    required this.itemName,
    required this.stockUom,
    required this.qty,
    required this.warehouse,
    required this.status,
    required this.standardCost,
    required this.unitCost,
    this.configuration,
  });

  factory WorkOrderSummary.fromJson(Map<String, dynamic> json) => WorkOrderSummary(
        name: json['name'] as String,
        postingDate: _date(json['posting_date'])!,
        item: json['production_item'] as String,
        itemName: json['item_name'] as String,
        stockUom: json['stock_uom'] as String? ?? '',
        qty: _num(json['qty']),
        warehouse: json['warehouse'] as String? ?? '',
        status: WorkOrderStatus.parse(json['status'] as String?),
        standardCost: _num(json['standard_cost']),
        unitCost: _num(json['unit_cost']),
        configuration: json['configuration_description'] as String?,
      );

  final String name;
  final DateTime postingDate;
  final String item;
  final String itemName;
  final String stockUom;
  final double qty;
  final String warehouse;
  final WorkOrderStatus status;
  final double standardCost;

  /// Costo effettivo al pezzo (dopo la conferma).
  final double unitCost;
  final String? configuration;
}

/// Materiale di un ordine: previsto dalla distinta ed effettivo.
class WorkOrderItem {
  const WorkOrderItem({
    required this.id,
    required this.itemCode,
    required this.itemName,
    required this.stockUom,
    required this.requiredQty,
    required this.consumedQty,
  });

  factory WorkOrderItem.fromJson(Map<String, dynamic> json) => WorkOrderItem(
        id: json['name'] as String,
        itemCode: json['item_code'] as String,
        itemName: json['item_name'] as String,
        stockUom: json['stock_uom'] as String? ?? '',
        requiredQty: _num(json['required_qty']),
        consumedQty: _num(json['consumed_qty']),
      );

  final String id;
  final String itemCode;
  final String itemName;
  final String stockUom;
  final double requiredQty;
  final double consumedQty;
}

/// Ordine di produzione completo.
class WorkOrder {
  const WorkOrder({
    required this.name,
    required this.postingDate,
    required this.item,
    required this.itemName,
    required this.stockUom,
    required this.bom,
    required this.qty,
    required this.warehouse,
    required this.status,
    required this.standardCost,
    required this.materialCost,
    required this.operatingCost,
    required this.unitCost,
    required this.items,
    this.stockEntry,
    this.configuration,
    this.reversalReason,
  });

  factory WorkOrder.fromJson(Map<String, dynamic> json) => WorkOrder(
        name: json['name'] as String,
        postingDate: _date(json['posting_date'])!,
        item: json['production_item'] as String,
        itemName: json['item_name'] as String,
        stockUom: json['stock_uom'] as String? ?? '',
        bom: json['bom'] as String,
        qty: _num(json['qty']),
        warehouse: json['warehouse'] as String? ?? '',
        status: WorkOrderStatus.parse(json['status'] as String?),
        standardCost: _num(json['standard_cost']),
        materialCost: _num(json['material_cost']),
        operatingCost: _num(json['operating_cost']),
        unitCost: _num(json['unit_cost']),
        stockEntry: json['stock_entry'] as String?,
        configuration: json['configuration_description'] as String?,
        reversalReason: json['reversal_reason'] as String?,
        items: _list(json['items'], WorkOrderItem.fromJson),
      );

  final String name;
  final DateTime postingDate;
  final String item;
  final String itemName;
  final String stockUom;
  final String bom;
  final double qty;
  final String warehouse;
  final WorkOrderStatus status;
  final double standardCost;
  final double materialCost;
  final double operatingCost;
  final double unitCost;
  final List<WorkOrderItem> items;

  /// Movimento di magazzino della produzione (dopo la conferma).
  final String? stockEntry;
  final String? configuration;
  final String? reversalReason;

  bool get isDraft => status == WorkOrderStatus.draft;
}
