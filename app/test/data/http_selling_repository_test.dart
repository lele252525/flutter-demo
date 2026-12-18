import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/http/http_selling_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Repository delle vendite contro un server finto: le risposte hanno la stessa
/// forma JSON del gestionale (SellingController).
void main() {
  const base = 'http://shop.test:8082';
  const lineId = '5a1c2f2e-0000-0000-0000-000000000001';

  http.Response json(Object body, [int status = 200]) =>
      http.Response(jsonEncode(body), status, headers: {'content-type': 'application/json; charset=utf-8'});

  final orderJson = {
    'name': 'SAL-ORD-2026-00001',
    'customer': 'CLI-00001',
    'customer_name': 'Studio Optometrico Verdi Snc',
    'transaction_date': '2026-12-10',
    'delivery_date': '2026-12-15',
    'set_warehouse': 'Negozio',
    'customer_po': 'ord. 45',
    'quotation': null,
    'status': 'To Deliver and Bill',
    'total_qty': 3.0,
    'net_total': 85.5,
    'total_taxes': 18.81,
    'grand_total': 104.31,
    'per_delivered': 33.33,
    'per_billed': 0.0,
    'remarks': null,
    'owner': 'u-1',
    'items': [
      {
        'name': lineId,
        'idx': 1,
        'item_code': 'LENTI-GIORN',
        'item_name': 'Lenti a contatto giornaliere',
        'qty': 3.0,
        'uom': 'Conf',
        'stock_uom': 'Pz',
        'conversion_factor': 30.0,
        'stock_qty': 90.0,
        'rate': 30.0,
        'discount_pct': 5.0,
        'amount': 85.5,
        'vat_rate': 22.0,
        'vat_nature': null,
        'delivery_date': '2026-12-15',
        'warehouse': 'Negozio',
        'delivered_qty': 1.0,
        'billed_qty': 0.0,
        'actual_qty': 45.0,
        'remarks': null,
        'pending_qty': 2.0,
        'to_bill_qty': 3.0,
        'net_rate': 28.5,
      },
    ],
  };

  final noteJson = {
    'name': 'DDT-2026-00004',
    'customer': 'CLI-00001',
    'customer_name': 'Studio Optometrico Verdi Snc',
    'posting_date': '2026-12-18',
    'set_warehouse': 'Negozio',
    'transport_reason': 'Vendita',
    'transport_by': 'Vettore',
    'carrier': 'Corriere Espresso',
    'packages': 2,
    'gross_weight': 3.5,
    'net_weight': null,
    'transport_start': '2026-12-18T10:00:00+01:00',
    'is_return': false,
    'return_against': null,
    'status': 'To Bill',
    'net_total': 57.0,
    'grand_total': 69.54,
    'total_cost': 22.0,
    'per_billed': 0.0,
    'stock_entry': 'MAT-STE-2026-00020',
    'numbered': true,
    'billable': true,
    'margin': 35.0,
    'items': [
      {
        'name': '5a1c2f2e-0000-0000-0000-000000000009',
        'item_code': 'LENTI-GIORN',
        'item_name': 'Lenti a contatto giornaliere',
        'qty': 2.0,
        'uom': 'Conf',
        'amount': 57.0,
        'sales_order': 'SAL-ORD-2026-00001',
        'so_detail': lineId,
        'batch_detail': 'L2=40;L1=20',
        'returned_qty': 0.0,
      },
    ],
  };

  late List<http.Request> sent;

  HttpSellingRepository repositoryReplying(Future<http.Response> Function(http.Request) handler) {
    sent = [];
    return HttpSellingRepository(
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
            'name': 'SAL-ORD-2026-00001',
            'customer': 'CLI-00001',
            'customer_name': 'Studio Optometrico Verdi Snc',
            'transaction_date': '2026-12-10',
            'delivery_date': '2026-12-15',
            'status': 'To Deliver and Bill',
            'grand_total': 104.31,
            'per_delivered': 33.33,
            'per_billed': 0.0,
            'late': true,
          },
        ]));

    final rows = await repository.salesOrders(filter: SalesOrderFilter.late, customer: 'CLI-00001');

    expect(sent.single.url.path, '/api/manage/erp/sales-orders');
    expect(sent.single.url.queryParameters, {'status': 'late', 'customer': 'CLI-00001'});
    expect(sent.single.headers['authorization'], 'Bearer gettone');
    expect(rows.single.late, isTrue);
    expect(rows.single.status, SalesOrderStatus.toDeliverAndBill);
    expect(rows.single.status.toShip, isTrue);

    await repository.salesOrders(filter: SalesOrderFilter.all);
    expect(sent.last.url.queryParameters, isEmpty);
  });

  test('ordine: righe con il residuo, la giacenza e il prezzo netto', () async {
    final repository = repositoryReplying((_) async => json(orderJson));

    final o = await repository.salesOrder('SAL-ORD-2026-00001');

    expect(o.customerPo, 'ord. 45');
    final line = o.pendingLines.single;
    expect(line.id, lineId);
    expect(line.pendingQty, 2);
    expect(line.netRate, 28.5);
    // 45 pezzi = 1,5 confezioni: non bastano per le 2 che mancano
    expect(line.shortage, isTrue);
    expect(o.isLateOn(DateTime(2026, 12, 18)), isTrue);
  });

  test('spedizione: cliente dall\'ordine, righe collegate, trasporto, emesso subito', () async {
    final repository = repositoryReplying((request) async => request.method == 'GET' ? json(orderJson) : json(noteJson, 201));

    final note = await repository.ship('SAL-ORD-2026-00001', const [
      ShipLine(itemCode: 'LENTI-GIORN', qty: 2, uom: 'Conf', orderLine: lineId),
      ShipLine(itemCode: 'ALTRO', qty: 0, orderLine: 'x'),
    ], shipment: const Shipment(transportBy: 'Vettore', carrier: ' Corriere Espresso ', packages: 2, grossWeight: 3.5));

    final post = sent.last;
    expect(post.method, 'POST');
    expect(post.url.path, '/api/manage/erp/delivery-notes');
    expect(post.url.queryParameters, {'submit': 'true'});
    expect(jsonDecode(post.body), {
      'customer': 'CLI-00001',
      'set_warehouse': 'Negozio',
      'transport_reason': 'Vendita',
      'transport_by': 'Vettore',
      'carrier': 'Corriere Espresso',
      'packages': 2,
      'gross_weight': 3.5,
      'items': [
        {'item_code': 'LENTI-GIORN', 'qty': 2.0, 'uom': 'Conf', 'so_detail': lineId},
      ],
    });
    expect(note.name, 'DDT-2026-00004');
    expect(note.numbered, isTrue);
    expect(note.status, DeliveryNoteStatus.toBill);
    expect(note.items.single.batches, 'L2 × 40, L1 × 20');
    expect(note.stockEntry, 'MAT-STE-2026-00020');
  });

  test('il gestionale spiega perché rifiuta (422)', () async {
    final repository = repositoryReplying((request) async => request.method == 'GET'
        ? json(orderJson)
        : json({'message': 'Riga 1: in Negozio di LENTI-GIORN ci sono solo 45 Pz'}, 422));

    expect(
      () => repository.ship('SAL-ORD-2026-00001', const [ShipLine(itemCode: 'LENTI-GIORN', qty: 2, orderLine: lineId)]),
      throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('ci sono solo 45'))),
    );
  });

  test('DDT e clienti', () async {
    final repository = repositoryReplying((request) async => switch (request.url.path) {
          '/api/manage/erp/delivery-notes' => json([
              {
                'name': 'DDT-2026-00004',
                'customer': 'CLI-00001',
                'customer_name': 'Studio Optometrico Verdi Snc',
                'posting_date': '2026-12-18',
                'transport_reason': 'Vendita',
                'is_return': false,
                'status': 'To Bill',
                'grand_total': 69.54,
                'per_billed': 0.0,
                'packages': 2,
                'orders': 'SAL-ORD-2026-00001',
              },
            ]),
          '/api/manage/erp/customers' => json([
              {
                'name': 'CLI-00001',
                'customer_name': 'Studio Optometrico Verdi Snc',
                'tax_id': '02987654320',
                'city': 'Milano',
                'phone': null,
                'email': null,
                'disabled': false,
                'open_orders': 1,
                'to_bill': 2,
                'outstanding': 0.0,
                'overdue': 0.0,
              },
            ]),
          _ => json({
              'name': 'CLI-00001',
              'customer_name': 'Studio Optometrico Verdi Snc',
              'individual': false,
              'country': 'IT',
              'tax_id': '02987654320',
              'pincode': '20121',
              'city': 'Milano',
              'province': 'MI',
              'sdi_code': 'M5UXCR1',
              'payment_days': 30,
              'payment_end_of_month': true,
              'payment_terms': '30 gg data fattura fine mese',
              'discount_pct': 5.0,
              'disabled': false,
            }),
        });

    final notes = await repository.deliveryNotes(filter: DeliveryNoteFilter.returns);
    expect(sent.last.url.queryParameters, {'status': 'returns'});
    expect(notes.single.packages, 2);
    expect(notes.single.orders, 'SAL-ORD-2026-00001');

    final customers = await repository.customers(query: ' verdi ');
    expect(sent.last.url.queryParameters, {'q': 'verdi'});
    expect(customers.single.toBill, 2);

    final c = await repository.customer('CLI-00001');
    expect(sent.last.url.path, '/api/manage/erp/customers/CLI-00001');
    expect(c.paymentTerms, '30 gg data fattura fine mese');
    expect(c.place, '20121 Milano (MI)');
    expect(c.discountPct, 5);
  });
}
