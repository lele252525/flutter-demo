import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart' show BackendAccess;
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Magazzino dal gestionale del backend Spring Boot (`/api/manage/erp`).
class HttpStockRepository implements StockRepository {
  HttpStockRepository(this._api, this._access);

  final ApiClient _api;
  final BackendAccess _access;

  static const _base = '/api/manage/erp';

  @override
  Future<List<StockItem>> searchItems({String? query, StockFilter filter = StockFilter.all}) async {
    final q = query?.trim() ?? '';
    final response = await _call('GET', '$_base/items', query: {
      if (q.isNotEmpty) 'q': q,
      if (filter != StockFilter.all) 'filter': filter.apiValue,
      'limit': '300',
    });
    return [for (final json in _ok(response).jsonList) StockItem.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<BatchStock>> expiringBatches() async {
    final response = await _call('GET', '$_base/batches', query: {'expiring': 'true'});
    return [for (final json in _ok(response).jsonList) BatchStock.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<ItemDetail> item(String code) async =>
      ItemDetail.fromJson(_ok(await _call('GET', '$_base/items/${Uri.encodeComponent(code)}')).json);

  @override
  Future<ItemDetail?> itemByBarcode(String barcode) async {
    final response = await _call('GET', '$_base/items/barcode/${Uri.encodeComponent(barcode.trim())}');
    if (response.statusCode == 404) return null;
    return ItemDetail.fromJson(_ok(response).json);
  }

  @override
  Future<List<StockMovement>> movements(String itemCode, {int limit = 20}) async {
    final response =
        await _call('GET', '$_base/reports/stock-ledger', query: {'item': itemCode, 'limit': '$limit'});
    return [for (final json in _ok(response).jsonList) StockMovement.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<Warehouse>> warehouses() async {
    final response = await _call('GET', '$_base/warehouses');
    return [
      for (final json in _ok(response).jsonList)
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
    final response = await _call('POST', '$_base/stock-entries', query: {'submit': 'true'}, body: {
      'purpose': 'Material Receipt',
      'to_warehouse': warehouse.name,
      if (notes != null && notes.trim().isNotEmpty) 'remarks': notes.trim(),
      'items': [for (final line in lines) line.toJson()],
    });
    final json = _ok(response).json;
    return (number: json['name'] as String, total: (json['total_amount'] as num?)?.toDouble() ?? 0);
  }

  /// Risposta d'errore → eccezione dell'app. 422 = il gestionale spiega perché.
  ApiResponse _ok(ApiResponse response) {
    if (response.isOk) return response;
    if (response.body case {'message': final String message} when response.statusCode == 422) {
      throw ValidationException(message);
    }
    throw ServerException(response.statusCode, response.errorCode);
  }

  /// Chiamata con il token; se il backend lo rifiuta (401) si rinnova e si riprova una volta.
  Future<ApiResponse> _call(String method, String path, {Map<String, String>? query, Object? body}) async {
    var response = await _send(method, path, query, body, forceRenew: false);
    if (response.statusCode == 401) {
      response = await _send(method, path, query, body, forceRenew: true);
    }
    return response;
  }

  Future<ApiResponse> _send(String method, String path, Map<String, String>? query, Object? body,
      {required bool forceRenew}) async {
    final access = await _access(forceRenew: forceRenew);
    final baseUrl = access.baseUrl;
    if (baseUrl == null) throw const ServerException(401, 'NO_SESSION');
    var url = Uri.parse(baseUrl).resolve(path);
    if (query != null && query.isNotEmpty) url = url.replace(queryParameters: query);
    return method == 'POST' ? _api.post(url, body ?? const {}, token: access.token) : _api.get(url, token: access.token);
  }
}
