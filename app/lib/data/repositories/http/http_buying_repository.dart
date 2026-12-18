import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/buying_repository.dart';
import 'package:app_negozi/data/repositories/http/erp_http.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart' show BackendAccess;
import 'package:app_negozi/data/services/api_client.dart';

/// Acquisti dal gestionale del backend Spring Boot (`/api/manage/erp`).
class HttpBuyingRepository with ErpHttp implements BuyingRepository {
  HttpBuyingRepository(this.api, this.access);

  @override
  final ApiClient api;

  @override
  final BackendAccess access;

  static const _base = ErpHttp.base;

  static String _enc(String s) => Uri.encodeComponent(s);

  @override
  Future<List<SupplierSummary>> suppliers({String? query}) async {
    final q = query?.trim() ?? '';
    final response = await request('GET', '$_base/suppliers', query: {if (q.isNotEmpty) 'q': q});
    return [for (final json in ok(response).jsonList) SupplierSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<Supplier> supplier(String name) async =>
      Supplier.fromJson(ok(await request('GET', '$_base/suppliers/${_enc(name)}')).json);

  @override
  Future<List<ItemSupplier>> supplierItems(String name) async {
    final response = await request('GET', '$_base/suppliers/${_enc(name)}/items');
    return [for (final json in ok(response).jsonList) ItemSupplier.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<PurchaseOrderSummary>> purchaseOrders({
    PurchaseOrderFilter filter = PurchaseOrderFilter.open,
    String? supplier,
  }) async {
    final response = await request('GET', '$_base/purchase-orders', query: {
      'status': ?filter.apiValue,
      'supplier': ?supplier,
    });
    return [for (final json in ok(response).jsonList) PurchaseOrderSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<PurchaseOrder> purchaseOrder(String name) async =>
      PurchaseOrder.fromJson(ok(await request('GET', '$_base/purchase-orders/${_enc(name)}')).json);

  @override
  Future<PurchaseOrder> confirmPurchaseOrder(String name) async =>
      PurchaseOrder.fromJson(ok(await request('POST', '$_base/purchase-orders/${_enc(name)}/submit')).json);

  @override
  Future<GoodsReceipt> receive(String order, List<ReceiptLine> lines, {String? deliveryNote}) async {
    final po = await purchaseOrder(order);
    final note = deliveryNote?.trim() ?? '';
    final response = await request('POST', '$_base/purchase-receipts', query: {'submit': 'true'}, body: {
      'supplier': po.supplier,
      if (note.isNotEmpty) 'supplier_delivery_note': note,
      'items': [for (final l in lines) l.toJson()],
    });
    return GoodsReceipt.fromJson(ok(response).json);
  }

  @override
  Future<List<PurchaseProposal>> proposals() async {
    final response = await request('GET', '$_base/purchase-proposals');
    return [for (final json in ok(response).jsonList) PurchaseProposal.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<String>> createOrders(List<PurchaseProposal> chosen, {Map<String, double> quantities = const {}}) async {
    final response = await request('POST', '$_base/purchase-proposals/orders', body: {
      'items': [for (final p in chosen) p.toChoiceJson(qty: quantities[p.itemCode])],
    });
    return [for (final n in ok(response).json['purchase_orders'] as List<dynamic>) n as String];
  }
}
