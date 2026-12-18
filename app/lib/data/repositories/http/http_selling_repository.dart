import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/http/erp_http.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart' show BackendAccess;
import 'package:app_negozi/data/repositories/selling_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Vendite dal gestionale del backend Spring Boot (`/api/manage/erp`).
class HttpSellingRepository with ErpHttp implements SellingRepository {
  HttpSellingRepository(this.api, this.access);

  @override
  final ApiClient api;

  @override
  final BackendAccess access;

  static const _base = ErpHttp.base;

  static String _enc(String s) => Uri.encodeComponent(s);

  @override
  Future<List<CustomerSummary>> customers({String? query}) async {
    final q = query?.trim() ?? '';
    final response = await request('GET', '$_base/customers', query: {if (q.isNotEmpty) 'q': q});
    return [for (final json in ok(response).jsonList) CustomerSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<Customer> customer(String name) async =>
      Customer.fromJson(ok(await request('GET', '$_base/customers/${_enc(name)}')).json);

  @override
  Future<List<SalesOrderSummary>> salesOrders({
    SalesOrderFilter filter = SalesOrderFilter.toDeliver,
    String? customer,
  }) async {
    final response = await request('GET', '$_base/sales-orders', query: {
      'status': ?filter.apiValue,
      'customer': ?customer,
    });
    return [for (final json in ok(response).jsonList) SalesOrderSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<SalesOrder> salesOrder(String name) async =>
      SalesOrder.fromJson(ok(await request('GET', '$_base/sales-orders/${_enc(name)}')).json);

  @override
  Future<SalesOrder> confirmSalesOrder(String name) async =>
      SalesOrder.fromJson(ok(await request('POST', '$_base/sales-orders/${_enc(name)}/submit')).json);

  @override
  Future<DeliveryNote> ship(String order, List<ShipLine> lines, {Shipment shipment = const Shipment()}) async {
    final so = await salesOrder(order);
    final response = await request('POST', '$_base/delivery-notes', query: {'submit': 'true'}, body: {
      'customer': so.customer,
      'set_warehouse': ?so.warehouse,
      'transport_reason': 'Vendita',
      ...shipment.toJson(),
      'items': [for (final l in lines) if (l.qty > 0) l.toJson()],
    });
    return DeliveryNote.fromJson(ok(response).json);
  }

  @override
  Future<List<DeliveryNoteSummary>> deliveryNotes({
    DeliveryNoteFilter filter = DeliveryNoteFilter.all,
    String? customer,
  }) async {
    final response = await request('GET', '$_base/delivery-notes', query: {
      'status': ?filter.apiValue,
      'customer': ?customer,
    });
    return [for (final json in ok(response).jsonList) DeliveryNoteSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<DeliveryNote> deliveryNote(String name) async =>
      DeliveryNote.fromJson(ok(await request('GET', '$_base/delivery-notes/${_enc(name)}')).json);
}
