import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/buying_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_buying_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/purchasing/purchase_order_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/receive_goods_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/supplier_screen.dart';

/// Acquisti nell'app, con il gestionale finto (niente server).
/// Ordine 1 (in ritardo): 4 confezioni da 30 lenti a contatto a 300 €, 1 già arrivata.
/// Ordine 2: 20 astucci a 2,40 € e 2 montature nere a 44 €. Ordine 3: bozza.
void main() {
  late FakeStockRepository stock;
  late FakeBuyingRepository buying;
  final year = DateTime.now().year;
  final po1 = 'PUR-ORD-$year-00001';
  final po2 = 'PUR-ORD-$year-00002';
  final po3 = 'PUR-ORD-$year-00003';

  setUp(() {
    stock = FakeStockRepository(delay: Duration.zero);
    buying = FakeBuyingRepository(stock, delay: Duration.zero);
  });

  group('Gestionale finto degli acquisti', () {
    test('ordini aperti, in ritardo e bozze', () async {
      expect((await buying.purchaseOrders()).map((o) => o.name), [po2, po1]);
      final late = await buying.purchaseOrders(filter: PurchaseOrderFilter.late);
      expect(late.single.name, po1);
      expect(late.single.late, isTrue);
      expect((await buying.purchaseOrders(filter: PurchaseOrderFilter.draft)).single.name, po3);

      final o = await buying.purchaseOrder(po1);
      expect(o.items.single.pendingQty, 3);
      expect(o.items.single.stockQty, 120);
      expect(o.perReceived, 25);
      expect(o.grandTotal, 1464);
    });

    test('la merce ricevuta entra in magazzino, in pezzi, al prezzo dell\'ordine', () async {
      final line = (await buying.purchaseOrder(po1)).items.single;
      final receipt = await buying.receive(po1, [
        ReceiptLine(itemCode: 'LENTI-GIORN', qty: 2, uom: 'Conf', orderLine: line.id),
      ], deliveryNote: 'DDT 9');

      expect(receipt.name, startsWith('MAT-PRE-'));
      expect(stock.fakeStock('LENTI-GIORN', 'Negozio'), 90 + 60);
      final after = await buying.purchaseOrder(po1);
      expect(after.items.single.receivedQty, 3);
      expect(after.status, PurchaseOrderStatus.toReceive);

      // ne manca una: due sono troppe
      expect(
        () => buying.receive(po1, [ReceiptLine(itemCode: 'LENTI-GIORN', qty: 2, orderLine: line.id)]),
        throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('restano da ricevere 1'))),
      );
      await buying.receive(po1, [ReceiptLine(itemCode: 'LENTI-GIORN', qty: 1, orderLine: line.id)]);
      expect((await buying.purchaseOrder(po1)).status, PurchaseOrderStatus.completed);
    });

    test('la bozza confermata diventa da ricevere', () async {
      final o = await buying.confirmPurchaseOrder(po3);
      expect(o.status, PurchaseOrderStatus.toReceive);
      expect(o.scheduleDate, isNotNull);
      expect(() => buying.confirmPurchaseOrder(po3), throwsA(isA<ValidationException>()));
    });

    test('dalle proposte agli ordini in bozza, uno per fornitore', () async {
      final proposals = await buying.proposals();
      final box = proposals.firstWhere((p) => p.itemCode == 'ASTUCCIO');
      final lens = proposals.firstWhere((p) => p.itemCode == 'LENTE-ORG');
      expect(box.supplierName, 'Accessori Ottica Snc');
      expect(box.qty, 20);
      expect(lens.supplier, isNull);

      expect(() => buying.createOrders([lens]), throwsA(isA<ValidationException>()));
      final created = await buying.createOrders([box], quantities: {'ASTUCCIO': 30});
      final o = await buying.purchaseOrder(created.single);
      expect(o.status, PurchaseOrderStatus.draft);
      expect(o.items.single.qty, 30);
    });

    test('fornitori e loro articoli', () async {
      expect((await buying.suppliers(query: 'milano')).single.supplierName, 'Lenti Italia Srl');
      final items = await buying.supplierItems('FOR-00002');
      expect(items.map((i) => i.itemCode), ['ASTUCCIO', 'MONT-NER']);
      expect((await buying.supplier('FOR-00001')).place, '20100 Milano (MI)');
    });
  });

  Widget app() => ProviderScope(
        overrides: [
          stockRepositoryProvider.overrideWithValue(stock),
          buyingRepositoryProvider.overrideWithValue(buying),
        ],
        child: MaterialApp.router(
          locale: const Locale('it'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          routerConfig: GoRouter(routes: [
            GoRoute(
              path: '/',
              builder: (_, _) => const PurchasingScreen(),
              routes: [
                GoRoute(
                  path: 'manage/stock/purchasing/order/:name',
                  builder: (_, state) => PurchaseOrderScreen(name: state.pathParameters['name']!),
                  routes: [
                    GoRoute(
                      path: 'receive',
                      builder: (_, state) => ReceiveGoodsScreen(order: state.pathParameters['name']!),
                    ),
                  ],
                ),
                GoRoute(
                  path: 'manage/stock/purchasing/supplier/:name',
                  builder: (_, state) => SupplierScreen(name: state.pathParameters['name']!),
                ),
              ],
            ),
          ]),
        ),
      );

  testWidgets('dall\'ordine in ritardo si riceve la merce contandola', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();

    expect(find.text('Lenti Italia Srl'), findsOneWidget);
    expect(find.text('In ritardo'), findsWidgets);
    await tester.tap(find.text('Lenti Italia Srl'));
    await tester.pumpAndSettle();

    expect(find.text('La consegna prevista è passata e manca ancora della merce.'), findsOneWidget);
    expect(find.text('ricevuti 1 di 4'), findsOneWidget);
    await tester.tap(find.byKey(const Key('receive-goods')));
    await tester.pumpAndSettle();

    // parte da quello che manca: 3 confezioni; si azzera e si contano 2
    expect(tester.widget<Text>(find.byKey(const Key('qty-LENTI-GIORN'))).data, '3');
    await tester.tap(find.byKey(const Key('reset-quantities')));
    await tester.pumpAndSettle();
    expect(tester.widget<FilledButton>(find.byKey(const Key('confirm-receipt'))).onPressed, isNull);
    await tester.tap(find.byTooltip('Aumenta'));
    await tester.tap(find.byTooltip('Aumenta'));
    await tester.pumpAndSettle();
    expect(tester.widget<Text>(find.byKey(const Key('qty-LENTI-GIORN'))).data, '2');

    await tester.enterText(find.byKey(const Key('delivery-note')), 'DDT 77');
    await tester.tap(find.byKey(const Key('confirm-receipt')));
    await tester.pumpAndSettle();
    await tester.tap(find.descendant(of: find.byType(AlertDialog), matching: find.byType(FilledButton)));
    await tester.pumpAndSettle();

    // si torna all'ordine, aggiornato
    expect(find.textContaining('Merce ricevuta: MAT-PRE-'), findsOneWidget);
    expect(find.text('ricevuti 3 di 4'), findsOneWidget);
    expect(stock.fakeStock('LENTI-GIORN', 'Negozio'), 150);
  });

  testWidgets('articolo a lotti: senza lotto non si conferma, con il lotto entra in quel lotto', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Accessori Ottica Snc'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('receive-goods')));
    await tester.pumpAndSettle();

    expect(find.text('Manca il lotto di Collirio idratante'), findsOneWidget);
    expect(tester.widget<FilledButton>(find.byKey(const Key('confirm-receipt'))).onPressed, isNull);

    await tester.enterText(
        find.descendant(of: find.byKey(const Key('batch-COLLIRIO')), matching: find.byType(TextField)), 'LOT-C3');
    await tester.pumpAndSettle();
    expect(find.text('Manca il lotto di Collirio idratante'), findsNothing);

    await tester.tap(find.byKey(const Key('confirm-receipt')));
    await tester.pumpAndSettle();
    await tester.tap(find.descendant(of: find.byType(AlertDialog), matching: find.byType(FilledButton)));
    await tester.pumpAndSettle();

    expect(find.textContaining('Merce ricevuta: MAT-PRE-'), findsOneWidget);
    expect(stock.fakeStock('COLLIRIO', 'Negozio'), 24);
    final detail = (await tester.runAsync(() => stock.item('COLLIRIO')))!;
    expect(detail.batches.firstWhere((b) => b.batchNo == 'LOT-C3').quantity, 10);
  });

  testWidgets('la bozza si conferma dalla sua scheda', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bozze'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Accessori Ottica Snc'));
    await tester.pumpAndSettle();

    expect(find.text("È una bozza: confermala quando mandi l'ordine al fornitore."), findsOneWidget);
    await tester.tap(find.byKey(const Key('confirm-purchase-order')));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, "Conferma l'ordine"));
    await tester.pumpAndSettle();

    expect(find.text('Ordine $po3 confermato'), findsOneWidget);
    expect(find.byKey(const Key('receive-goods')), findsOneWidget);
  });

  testWidgets('da ordinare: si crea l\'ordine in bozza per chi ha un fornitore', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Da ordinare'));
    await tester.pumpAndSettle();

    expect(find.textContaining('Nessun fornitore abituale'), findsOneWidget);
    expect(find.text("Crea l'ordine in bozza (1 articolo)"), findsOneWidget);

    // si ordinano 40 astucci invece di 20
    await tester.tap(find.byKey(const Key('proposal-ASTUCCIO')));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('proposal-qty')), '40');
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.text('40 Pz'), findsOneWidget);

    await tester.tap(find.byKey(const Key('create-orders')));
    await tester.pumpAndSettle();

    expect(find.text('PUR-ORD-$year-00004'), findsOneWidget);
    expect(find.text('Bozza'), findsOneWidget);
    expect(find.text('40 Pz'), findsOneWidget);
  });

  testWidgets('scheda del fornitore con articoli e ordini', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Fornitori'));
    await tester.pumpAndSettle();
    expect(find.text('1 ordine aperto'), findsNWidgets(2));
    await tester.tap(find.text('Lenti Italia Srl'));
    await tester.pumpAndSettle();

    expect(find.text('Pagamento: 60 gg data fattura fine mese'), findsOneWidget);
    expect(find.text('Consegna in 5 giorni'), findsOneWidget);
    expect(find.text('Lenti a contatto giornaliere'), findsOneWidget);
    expect(find.textContaining('300,00'), findsWidgets);
    expect(find.text(po1), findsOneWidget);
  });
}
