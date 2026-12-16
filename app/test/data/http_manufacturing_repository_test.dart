import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/http/http_manufacturing_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Repository della produzione contro un server finto: le risposte hanno la
/// stessa forma JSON del gestionale (ManufacturingController).
void main() {
  const base = 'http://shop.test:8082';

  http.Response json(Object body, [int status = 200]) =>
      http.Response(jsonEncode(body), status, headers: {'content-type': 'application/json; charset=utf-8'});

  final workOrderJson = {
    'name': 'MFG-WO-2026-00001',
    'posting_date': '2026-12-16',
    'production_item': 'OCC-VISTA',
    'item_name': 'Occhiale da vista completo',
    'stock_uom': 'Pz',
    'bom': 'BOM-OCC-VISTA-001',
    'bom_version': 1,
    'qty': 2.0,
    'warehouse': 'Negozio',
    'status': 'Completed',
    'standard_cost': 79.0,
    'material_cost': 138.0,
    'operating_cost': 20.0,
    'unit_cost': 79.0,
    'stock_entry': 'MAT-STE-2026-00009',
    'configuration': null,
    'configuration_description': null,
    'items': [
      {
        'name': '6f1c0d1e-0000-0000-0000-000000000001',
        'idx': 1,
        'bom_item': '6f1c0d1e-0000-0000-0000-0000000000aa',
        'item_code': 'MONT-NER',
        'item_name': 'Montatura nera',
        'stock_uom': 'Pz',
        'required_qty': 2.0,
        'consumed_qty': 2.0,
        'remarks': null,
      },
    ],
  };

  late List<http.Request> sent;

  HttpManufacturingRepository repositoryReplying(Future<http.Response> Function(http.Request) handler) {
    sent = [];
    return HttpManufacturingRepository(
      ApiClient(MockClient((request) {
        sent.add(request);
        return handler(request);
      })),
      ({bool forceRenew = false}) async => (baseUrl: base, token: 'gettone'),
    );
  }

  test('scheda della distinta: componenti, fasi e costo standard', () async {
    final repository = repositoryReplying((_) async => json({
          'bom': {
            'name': 'BOM-OCC-VISTA-001',
            'item': 'OCC-VISTA',
            'item_name': 'Occhiale da vista completo',
            'stock_uom': 'Pz',
            'version': 1,
            'description': null,
            'quantity': 1.0,
            'status': 'Released',
            'items': [
              {
                'name': 'r1', 'idx': 1, 'item_code': 'MONT-NER', 'item_name': 'Montatura nera', 'stock_uom': 'Pz',
                'qty': 1.0, 'uom': 'Pz', 'conversion_factor': 1.0, 'scrap_pct': 0.0, 'bom_view': 'All',
                'variant_group': 'COLORE', 'is_optional': false, 'is_default': true, 'parameter': null,
              },
            ],
            'operations': [
              {'workstation': 'LAB', 'workstation_name': 'Laboratorio', 'setup_time': 0.0, 'time_per_unit': 20.0},
            ],
          },
          'configurable': true,
          'standard_cost': 79.0,
          'material_cost_per_unit': 69.0,
          'labour_cost_per_unit': 10.0,
          'minutes_per_unit': 20.0,
          'cumulative_lead_time': 3,
        }));

    final bom = await repository.bom('BOM-OCC-VISTA-001');

    expect(sent.single.url.toString(), '$base/api/manage/erp/boms/BOM-OCC-VISTA-001');
    expect(sent.single.headers['Authorization'], 'Bearer gettone');
    expect(bom.status, BomStatus.released);
    expect(bom.canProduce, isTrue);
    expect(bom.configurable, isTrue);
    expect(bom.rows.single.variantGroup, 'COLORE');
    expect(bom.rows.single.isDefault, isTrue);
    expect(bom.operations.single.workstation, 'Laboratorio');
    expect(bom.standardCost, 79);
    expect(bom.cumulativeLeadTime, 3);
  });

  test('fabbisogni: quantità e magazzino nella richiesta', () async {
    final repository = repositoryReplying((_) async => json({
          'quantity': 2.5,
          'warehouse': 'Negozio',
          'components': [
            {
              'item_code': 'LENTE-ORG', 'item_name': 'Lente organica', 'stock_uom': 'Pz', 'required': 5.0,
              'stock': 3.0, 'reserved': 0.0, 'shortage': 2.0, 'category': null,
            },
          ],
          'raw_materials': [],
          'producible': false,
        }));

    final needs = await repository.requirements('BOM-OCC-VISTA-001', 2.5, warehouse: 'Negozio');

    expect(sent.single.url.toString(),
        '$base/api/manage/erp/boms/BOM-OCC-VISTA-001/requirements?qty=2.5&warehouse=Negozio');
    expect(needs.producible, isFalse);
    expect(needs.components.single.shortage, 2);
  });

  test('produrre subito usa /produce; la bozza usa /work-orders', () async {
    final repository = repositoryReplying((_) async => json(workOrderJson, 201));

    final order = await repository.produce('BOM-OCC-VISTA-001', 2, warehouse: 'Negozio');
    expect(sent.last.method, 'POST');
    expect(sent.last.url.toString(), '$base/api/manage/erp/boms/BOM-OCC-VISTA-001/produce');
    expect(jsonDecode(sent.last.body), {'bom': 'BOM-OCC-VISTA-001', 'qty': 2.0, 'warehouse': 'Negozio'});
    expect(order.status, WorkOrderStatus.completed);
    expect(order.unitCost, 79);
    expect(order.items.single.itemCode, 'MONT-NER');

    await repository.produce('BOM-OCC-VISTA-001', 1, confirm: false);
    expect(sent.last.url.toString(), '$base/api/manage/erp/work-orders');
    expect(jsonDecode(sent.last.body), {'bom': 'BOM-OCC-VISTA-001', 'qty': 1.0});
  });

  test('merce che manca: il messaggio del gestionale arriva all\'app', () async {
    final repository = repositoryReplying((_) async => json(
          {'code': 'VALIDATION_ERROR', 'message': 'Mancano 2 Pz di LENTE-ORG in Negozio'},
          422,
        ));

    expect(
      () => repository.confirmWorkOrder('MFG-WO-2026-00001'),
      throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('LENTE-ORG'))),
    );
  });

  test('elenco ordini con il filtro di stato', () async {
    final repository = repositoryReplying((_) async => json([
          {
            'name': 'MFG-WO-2026-00001', 'posting_date': '2026-12-16', 'production_item': 'OCC-VISTA',
            'item_name': 'Occhiale da vista completo', 'stock_uom': 'Pz', 'bom': 'BOM-OCC-VISTA-001',
            'bom_version': 1, 'qty': 2.0, 'warehouse': 'Negozio', 'status': 'Draft', 'standard_cost': 79.0,
            'unit_cost': 0.0, 'configuration_description': 'COLORE: BLU',
          },
        ]));

    final rows = await repository.workOrders(status: WorkOrderStatus.draft);

    expect(sent.single.url.toString(), '$base/api/manage/erp/work-orders?status=Draft');
    expect(rows.single.status, WorkOrderStatus.draft);
    expect(rows.single.configuration, 'COLORE: BLU');
  });
}
