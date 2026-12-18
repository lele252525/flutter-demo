import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/http/http_buying_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Repository degli acquisti contro un server finto: le risposte hanno la stessa
/// forma JSON del gestionale (BuyingController).
void main() {
  const base = 'http://shop.test:8082';
  const lineId = '0b6c2f2e-0000-0000-0000-000000000001';

  http.Response json(Object body, [int status = 200]) =>
      http.Response(jsonEncode(body), status, headers: {'content-type': 'application/json; charset=utf-8'});

  final orderJson = {
    'name': 'PUR-ORD-2026-00001',
    'supplier': 'FOR-00001',
    'supplier_name': 'Lenti Italia Srl',
    'transaction_date': '2026-12-10',
    'schedule_date': '2026-12-15',
    'set_warehouse': 'Negozio',
    'supplier_reference': null,
    'status': 'To Receive',
    'total_qty': 4.0,
    'net_total': 1080.0,
    'total_taxes': 237.6,
    'grand_total': 1317.6,
    'per_received': 25.0,
    'per_billed': 0.0,
    'remarks': null,
    'owner': 'u-1',
    'submitted_on': '2026-12-10T10:00:00+01:00',
    'submitted_by': 'u-1',
    'closed_on': null,
    'closed_by': null,
    'items': [
      {
        'name': lineId,
        'idx': 1,
        'item_code': 'LENTI-GIORN',
        'item_name': 'Lenti a contatto giornaliere',
        'supplier_part_no': 'LI-D30',
        'qty': 4.0,
        'uom': 'Conf',
        'stock_uom': 'Pz',
        'conversion_factor': 30.0,
        'stock_qty': 120.0,
        'rate': 300.0,
        'discount_pct': 10.0,
        'amount': 1080.0,
        'vat_rate': 22.0,
        'schedule_date': '2026-12-15',
        'warehouse': 'Negozio',
        'received_qty': 1.0,
        'billed_amt': 0.0,
        'remarks': null,
        'pending_qty': 3.0,
        'net_rate': 270.0,
      },
    ],
  };

  late List<http.Request> sent;

  HttpBuyingRepository repositoryReplying(Future<http.Response> Function(http.Request) handler) {
    sent = [];
    return HttpBuyingRepository(
      ApiClient(MockClient((request) {
        sent.add(request);
        return handler(request);
      })),
      ({bool forceRenew = false}) async => (baseUrl: base, token: 'gettone'),
    );
  }

  test('elenco degli ordini: filtro nella query, ritardo e percentuale', () async {
    final repository = repositoryReplying((_) async => json([
          {
            'name': 'PUR-ORD-2026-00001',
            'supplier': 'FOR-00001',
            'supplier_name': 'Lenti Italia Srl',
            'transaction_date': '2026-12-10',
            'schedule_date': '2026-12-15',
            'set_warehouse': 'Negozio',
            'status': 'To Receive',
            'total_qty': 4.0,
            'net_total': 1080.0,
            'grand_total': 1317.6,
            'per_received': 25.0,
            'per_billed': 0.0,
            'late': true,
            'items': 1,
          },
        ]));

    final rows = await repository.purchaseOrders(filter: PurchaseOrderFilter.late, supplier: 'FOR-00001');

    expect(sent.single.url.path, '/api/manage/erp/purchase-orders');
    expect(sent.single.url.queryParameters, {'status': 'late', 'supplier': 'FOR-00001'});
    expect(sent.single.headers['authorization'], 'Bearer gettone');
    expect(rows.single.late, isTrue);
    expect(rows.single.status, PurchaseOrderStatus.toReceive);
    expect(rows.single.perReceived, 25);

    await repository.purchaseOrders(filter: PurchaseOrderFilter.all);
    expect(sent.last.url.queryParameters, isEmpty);
  });

  test('ordine: righe con il residuo e il prezzo netto calcolati dal gestionale', () async {
    final repository = repositoryReplying((_) async => json(orderJson));

    final o = await repository.purchaseOrder('PUR-ORD-2026-00001');

    expect(o.isOpen, isTrue);
    final line = o.pendingLines.single;
    expect(line.id, lineId);
    expect(line.pendingQty, 3);
    expect(line.netRate, 270);
    expect(line.stockQty, 120);
    expect(line.supplierPartNo, 'LI-D30');
  });

  test('ricevimento: fornitore preso dall\'ordine, righe collegate, confermato subito', () async {
    final repository = repositoryReplying((request) async => request.method == 'GET'
        ? json(orderJson)
        : json({'name': 'MAT-PRE-2026-00003', 'status': 'Completed', 'stock_entry': 'MAT-STE-2026-00010',
            'total_qty': 2.0, 'net_total': 540.0}, 201));

    final receipt = await repository.receive('PUR-ORD-2026-00001', const [
      ReceiptLine(itemCode: 'LENTI-GIORN', qty: 2, uom: 'Conf', rate: 270, orderLine: lineId, warehouse: 'Negozio'),
    ], deliveryNote: ' DDT 9 ');

    final post = sent.last;
    expect(post.method, 'POST');
    expect(post.url.path, '/api/manage/erp/purchase-receipts');
    expect(post.url.queryParameters, {'submit': 'true'});
    expect(jsonDecode(post.body), {
      'supplier': 'FOR-00001',
      'supplier_delivery_note': 'DDT 9',
      'items': [
        {'item_code': 'LENTI-GIORN', 'qty': 2.0, 'uom': 'Conf', 'rate': 270.0, 'purchase_order_item': lineId,
          'warehouse': 'Negozio'},
      ],
    });
    expect(receipt.name, 'MAT-PRE-2026-00003');
    expect(receipt.stockEntry, 'MAT-STE-2026-00010');
  });

  test('lotto e scadenza viaggiano con la riga', () {
    final json = ReceiptLine(itemCode: 'COLLIRIO-10', qty: 4, batchNo: ' LOT-9 ', expiryDate: DateTime(2028, 6, 3)).toJson();
    expect(json['batch_no'], 'LOT-9');
    expect(json['expiry_date'], '2028-06-03');
    expect(const ReceiptLine(itemCode: 'A', qty: 1, batchNo: ' ').toJson().containsKey('batch_no'), isFalse);
  });

  test('il gestionale spiega perché rifiuta (422)', () async {
    final repository = repositoryReplying((request) async => request.method == 'GET'
        ? json(orderJson)
        : json({'message': 'Riga 1: di LENTI-GIORN restano da ricevere 3 Conf'}, 422));

    expect(
      () => repository.receive('PUR-ORD-2026-00001', const [ReceiptLine(itemCode: 'LENTI-GIORN', qty: 5)]),
      throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('restano da ricevere 3'))),
    );
  });

  test('proposte e ordini creati dalle proposte', () async {
    final repository = repositoryReplying((request) async => request.method == 'GET'
        ? json([
            {
              'item_code': 'ASTUCCIO',
              'item_name': 'Astuccio rigido',
              'warehouse': 'Negozio',
              'stock_uom': 'Pz',
              'actual_qty': 0.0,
              'projected_qty': 0.0,
              'reorder_level': 10.0,
              'needed_stock_qty': 10.0,
              'supplier': 'FOR-00002',
              'supplier_name': 'Accessori Ottica Snc',
              'uom': 'Pz',
              'conversion_factor': 1.0,
              'qty': 20.0,
              'rate': 2.4,
              'amount': 48.0,
              'lead_time_days': 3,
              'price_source': 'prezzo concordato con il fornitore',
            },
          ])
        : json({'purchase_orders': ['PUR-ORD-2026-00007']}, 201));

    final proposals = await repository.proposals();
    expect(proposals.single.qty, 20);
    expect(proposals.single.supplierName, 'Accessori Ottica Snc');

    final created = await repository.createOrders(proposals, quantities: {'ASTUCCIO': 30});
    expect(sent.last.url.path, '/api/manage/erp/purchase-proposals/orders');
    expect(jsonDecode(sent.last.body), {
      'items': [
        {'item_code': 'ASTUCCIO', 'warehouse': 'Negozio', 'supplier': 'FOR-00002', 'qty': 30.0, 'uom': 'Pz'},
      ],
    });
    expect(created, ['PUR-ORD-2026-00007']);
  });

  test('fornitore: termini di pagamento già scritti dal gestionale', () async {
    final repository = repositoryReplying((_) async => json({
          'name': 'FOR-00001',
          'supplier_name': 'Lenti Italia Srl',
          'individual': false,
          'country': 'IT',
          'tax_id': '01234567897',
          'fiscal_code': null,
          'address_line': 'Via dei Mille 12',
          'pincode': '20100',
          'city': 'Milano',
          'province': 'MI',
          'email': null,
          'phone': '02 1234567',
          'pec': null,
          'iban': null,
          'contact_person': null,
          'payment_days': 60,
          'payment_end_of_month': true,
          'lead_time_days': 5,
          'notes': null,
          'disabled': false,
          'payment_terms': '60 gg data fattura fine mese',
        }));

    final s = await repository.supplier('FOR-00001');
    expect(sent.single.url.path, '/api/manage/erp/suppliers/FOR-00001');
    expect(s.paymentTerms, '60 gg data fattura fine mese');
    expect(s.place, '20100 Milano (MI)');
    expect(s.leadTimeDays, 5);
  });
}
