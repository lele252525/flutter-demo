import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/http/erp_http.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart' show BackendAccess;
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Magazzino dal gestionale del backend Spring Boot (`/api/manage/erp`).
class HttpStockRepository with ErpHttp implements StockRepository {
  HttpStockRepository(this.api, this.access);

  @override
  final ApiClient api;

  @override
  final BackendAccess access;

  static const _base = ErpHttp.base;

  @override
  Future<List<StockItem>> searchItems({String? query, StockFilter filter = StockFilter.all}) async {
    final q = query?.trim() ?? '';
    final response = await request('GET', '$_base/items', query: {
      if (q.isNotEmpty) 'q': q,
      if (filter != StockFilter.all) 'filter': filter.apiValue,
      'limit': '300',
    });
    return [for (final json in ok(response).jsonList) StockItem.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<BatchStock>> expiringBatches() async {
    final response = await request('GET', '$_base/batches', query: {'expiring': 'true'});
    return [for (final json in ok(response).jsonList) BatchStock.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<ItemDetail> item(String code) async =>
      ItemDetail.fromJson(ok(await request('GET', '$_base/items/${Uri.encodeComponent(code)}')).json);

  @override
  Future<ItemDetail?> itemByBarcode(String barcode) async {
    final response = await request('GET', '$_base/items/barcode/${Uri.encodeComponent(barcode.trim())}');
    if (response.statusCode == 404) return null;
    return ItemDetail.fromJson(ok(response).json);
  }

  @override
  Future<List<StockMovement>> movements(String itemCode, {int limit = 20}) async {
    final response =
        await request('GET', '$_base/reports/stock-ledger', query: {'item': itemCode, 'limit': '$limit'});
    return [for (final json in ok(response).jsonList) StockMovement.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<Warehouse>> warehouses() async {
    final response = await request('GET', '$_base/warehouses');
    return [
      for (final json in ok(response).jsonList)
        if (json['is_group'] != true && json['disabled'] != true) Warehouse(json['name'] as String),
    ];
  }

  @override
  Future<ReceiptResult> receive({
    required Warehouse warehouse,
    required List<ReceiptLine> lines,
    String? notes,
  }) async {
    // ?submit=true: si salva e si conferma insieme (come "Conferma" nel gestionale web)
    final response = await request('POST', '$_base/stock-entries', query: {'submit': 'true'}, body: {
      'purpose': 'Material Receipt',
      'to_warehouse': warehouse.name,
      if (notes != null && notes.trim().isNotEmpty) 'remarks': notes.trim(),
      'items': [for (final line in lines) line.toJson()],
    });
    final json = ok(response).json;
    return (number: json['name'] as String, total: (json['total_amount'] as num?)?.toDouble() ?? 0);
  }
}
