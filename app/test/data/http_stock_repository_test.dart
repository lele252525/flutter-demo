import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/http/http_stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Repository del magazzino contro un server finto: le risposte hanno la
/// stessa forma JSON del gestionale (copiate dalle API vere).
void main() {
  const base = 'http://shop.test:8082';

  http.Response json(Object body, [int status = 200]) =>
      http.Response(jsonEncode(body), status, headers: {'content-type': 'application/json; charset=utf-8'});

  final itemJson = {
    'item': {
      'item_code': 'MONT-RB01',
      'item_name': 'Montatura Classic nera',
      'item_group': 'Prodotti',
      'stock_uom': 'Pz',
      'brand': null,
      'description': null,
      'is_stock_item': true,
      'disabled': false,
      'valuation_rate': 40.0,
      'standard_rate': 120.0,
      'barcodes': [
        {'barcode': '8001234567897', 'barcode_type': 'EAN', 'uom': null},
        {'barcode': '8001234567880', 'barcode_type': 'EAN', 'uom': 'Conf'},
      ],
      'uoms': [
        {'uom': 'Pz', 'conversion_factor': 1.0},
        {'uom': 'Conf', 'conversion_factor': 6.0},
      ],
    },
    'stock': [
      {'warehouse': 'Negozio', 'actual_qty': 5.0, 'valuation_rate': 43.0, 'stock_value': 215.0},
    ],
    'prices': [
      {'price_list': 'Listino vendita', 'uom': 'Pz', 'price_list_rate': 120.0, 'selling': true},
    ],
  };

  late List<http.Request> sent;
  late List<bool> renewals;

  HttpStockRepository repositoryReplying(Future<http.Response> Function(http.Request) handler) {
    sent = [];
    renewals = [];
    return HttpStockRepository(
      ApiClient(MockClient((request) {
        sent.add(request);
        return handler(request);
      })),
      ({bool forceRenew = false}) async {
        renewals.add(forceRenew);
        return (baseUrl: base, token: forceRenew ? 'nuovo' : 'vecchio');
      },
    );
  }

  test('cerca gli articoli e legge giacenza e prezzo', () async {
    final repository = repositoryReplying((_) async => json([
          {
            'item_code': 'ASTUCCIO',
            'item_name': 'Astuccio rigido',
            'item_group': 'Prodotti',
            'stock_uom': 'Pz',
            'disabled': false,
            'is_stock_item': true,
            'actual_qty': 0.0,
            'stock_value': 0.0,
            'standard_rate': 9.0,
          },
        ]));

    final items = await repository.searchItems(query: ' astuc ');

    expect(sent.single.url.toString(), '$base/api/manage/erp/items?q=astuc&limit=300');
    expect(sent.single.headers['Authorization'], 'Bearer vecchio');
    expect(items.single.name, 'Astuccio rigido');
    expect(items.single.isOutOfStock, isTrue);
    expect(items.single.price, 9);
  });

  test('scheda articolo: confezioni, codici a barre e giacenza per magazzino', () async {
    final repository = repositoryReplying((_) async => json(itemJson));

    final item = await repository.item('MONT-RB01');

    expect(item.units, ['Pz', 'Conf']);
    expect(item.packs.single, (uom: 'Conf', factor: 6.0));
    expect(item.unitOfBarcode('8001234567880'), 'Conf');
    expect(item.unitOfBarcode('8001234567897'), 'Pz');
    expect(item.totalQuantity, 5);
    expect(item.stock.single.unitCost, 43);
  });

  test('codice a barre sconosciuto: null, non un errore', () async {
    final repository = repositoryReplying((_) async => json({'code': 'NOT_FOUND', 'message': 'non trovato'}, 404));

    expect(await repository.itemByBarcode('000'), isNull);
    expect(sent.single.url.path, '/api/manage/erp/items/barcode/000');
  });

  test('il carico si manda già confermato, con le righe del modulo', () async {
    final repository = repositoryReplying((_) async => json({'name': 'MAT-STE-2026-00007', 'total_amount': 135.0}));

    final result = await repository.receive(
      warehouse: const Warehouse('Negozio'),
      lines: [
        const ReceiptLine(id: 1, itemCode: 'MONT-RB01', itemName: 'Montatura', uom: 'Pz', units: ['Pz'], quantity: 3, unitCost: 45),
        const ReceiptLine(id: 2, itemCode: 'LENTI', itemName: 'Lenti', uom: 'Conf', units: ['Pz', 'Conf'], quantity: 2),
        ReceiptLine(
          id: 3,
          itemCode: 'COLLIRIO',
          itemName: 'Collirio',
          uom: 'Pz',
          units: ['Pz'],
          quantity: 2,
          hasBatch: true,
          batchNo: ' L-77 ',
          expiryDate: DateTime(2027, 3, 9),
          serials: ['A1', 'A2'],
        ),
      ],
      notes: '  bolla 123 ',
    );

    expect(sent.single.method, 'POST');
    expect(sent.single.url.toString(), '$base/api/manage/erp/stock-entries?submit=true');
    expect(jsonDecode(sent.single.body), {
      'purpose': 'Material Receipt',
      'to_warehouse': 'Negozio',
      'remarks': 'bolla 123',
      'items': [
        {'item_code': 'MONT-RB01', 'qty': 3, 'uom': 'Pz', 'basic_rate': 45},
        {'item_code': 'LENTI', 'qty': 2, 'uom': 'Conf'}, // senza costo: lo decide il gestionale
        {
          'item_code': 'COLLIRIO',
          'qty': 2,
          'uom': 'Pz',
          'batch_no': 'L-77',
          'expiry_date': '2027-03-09',
          'serial_no': 'A1\nA2',
        },
      ],
    });
    expect(result.number, 'MAT-STE-2026-00007');
    expect(result.total, 135);
  });

  test('il gestionale rifiuta (422): il suo messaggio arriva così com\'è', () async {
    final repository = repositoryReplying((_) async =>
        json({'code': 'VALIDATION_ERROR', 'message': "L'unità Kg non è valida per l'articolo X"}, 422));

    expect(
      () => repository.receive(warehouse: const Warehouse('Negozio'), lines: const []),
      throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('Kg'))),
    );
  });

  test('token rifiutato (401): si rinnova e si riprova una volta', () async {
    final repository = repositoryReplying((request) async =>
        request.headers['Authorization'] == 'Bearer nuovo' ? json(<Object>[]) : json({}, 401));

    expect(await repository.warehouses(), isEmpty);
    expect(renewals, [false, true]);
  });

  test('magazzini: solo quelli veri e attivi, non i raggruppamenti', () async {
    final repository = repositoryReplying((_) async => json([
          {'name': 'Tutti i magazzini', 'is_group': true, 'disabled': false},
          {'name': 'Negozio', 'is_group': false, 'disabled': false},
          {'name': 'Vecchio', 'is_group': false, 'disabled': true},
        ]));

    expect(await repository.warehouses(), [const Warehouse('Negozio')]);
  });
}
