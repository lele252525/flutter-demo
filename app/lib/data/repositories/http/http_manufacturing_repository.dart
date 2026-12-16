import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/http/erp_http.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart' show BackendAccess;
import 'package:app_negozi/data/repositories/manufacturing_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Produzione dal gestionale del backend Spring Boot (`/api/manage/erp`).
class HttpManufacturingRepository with ErpHttp implements ManufacturingRepository {
  HttpManufacturingRepository(this.api, this.access);

  @override
  final ApiClient api;

  @override
  final BackendAccess access;

  static const _base = ErpHttp.base;

  static String _enc(String s) => Uri.encodeComponent(s);

  static String _qty(double q) => q == q.roundToDouble() ? q.toInt().toString() : q.toString();

  @override
  Future<List<BomSummary>> boms({String? query, bool releasedOnly = false}) async {
    final q = query?.trim() ?? '';
    final response = await request('GET', '$_base/boms', query: {
      if (q.isNotEmpty) 'q': q,
      if (releasedOnly) 'status': BomStatus.released.apiValue,
    });
    return [for (final json in ok(response).jsonList) BomSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<List<BomSummary>> bomsOf(String itemCode) async {
    final all = await boms(query: itemCode);
    return [for (final b in all) if (b.item == itemCode) b]..sort((a, b) => b.version.compareTo(a.version));
  }

  @override
  Future<BomDetail> bom(String name) async =>
      BomDetail.fromJson(ok(await request('GET', '$_base/boms/${_enc(name)}')).json);

  @override
  Future<BomCosts> costs(String name, {double? quantity}) async => BomCosts.fromJson(ok(await request(
        'GET',
        '$_base/boms/${_enc(name)}/costs',
        query: {if (quantity != null) 'qty': _qty(quantity)},
      )).json);

  @override
  Future<Requirements> requirements(String name, double quantity, {String? warehouse}) async =>
      Requirements.fromJson(ok(await request('GET', '$_base/boms/${_enc(name)}/requirements', query: {
        'qty': _qty(quantity),
        'warehouse': ?warehouse,
      })).json);

  @override
  Future<WorkOrder> produce(String bom, double quantity, {String? warehouse, bool confirm = true}) async {
    final body = {'bom': bom, 'qty': quantity, 'warehouse': ?warehouse};
    // produce = ordine creato e confermato insieme; work-orders = solo la bozza
    final response = confirm
        ? await request('POST', '$_base/boms/${_enc(bom)}/produce', body: body)
        : await request('POST', '$_base/work-orders', body: body);
    return WorkOrder.fromJson(ok(response).json);
  }

  @override
  Future<List<WorkOrderSummary>> workOrders({WorkOrderStatus? status}) async {
    final response = await request('GET', '$_base/work-orders', query: {
      if (status != null) 'status': status.apiValue,
    });
    return [for (final json in ok(response).jsonList) WorkOrderSummary.fromJson(json as Map<String, dynamic>)];
  }

  @override
  Future<WorkOrder> workOrder(String name) async =>
      WorkOrder.fromJson(ok(await request('GET', '$_base/work-orders/${_enc(name)}')).json);

  @override
  Future<WorkOrder> confirmWorkOrder(String name) async =>
      WorkOrder.fromJson(ok(await request('POST', '$_base/work-orders/${_enc(name)}/confirm')).json);
}
