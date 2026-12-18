import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/fake/fake_selling_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/selling_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/selling/customer_screen.dart';
import 'package:app_negozi/features/merchant/selling/delivery_note_screen.dart';
import 'package:app_negozi/features/merchant/selling/sales_order_screen.dart';
import 'package:app_negozi/features/merchant/selling/selling_screen.dart';
import 'package:app_negozi/features/merchant/selling/ship_goods_screen.dart';

/// Vendite nell'app, con il gestionale finto (niente server).
/// Ordine 1 (in ritardo): 3 confezioni da 30 lenti a contatto a 30 € −5 %, 1 già consegnata.
/// Ordine 2: 2 occhiali da sole a 79 € e 6 colliri a 10 €. Ordine 3: bozza.
void main() {
  late FakeStockRepository stock;
  late FakeSellingRepository selling;
  final year = DateTime.now().year;
  final so1 = 'SAL-ORD-$year-00001';
  final so2 = 'SAL-ORD-$year-00002';
  final so3 = 'SAL-ORD-$year-00003';

  setUp(() {
    stock = FakeStockRepository(delay: Duration.zero);
    selling = FakeSellingRepository(stock, delay: Duration.zero);
  });

  group('Gestionale finto delle vendite', () {
    test('ordini da consegnare, in ritardo e bozze', () async {
      expect((await selling.salesOrders()).map((o) => o.name), [so1, so2]);
      final late = await selling.salesOrders(filter: SalesOrderFilter.late);
      expect(late.single.name, so1);
      expect(late.single.late, isTrue);
      expect((await selling.salesOrders(filter: SalesOrderFilter.draft)).single.name, so3);

      final o = await selling.salesOrder(so1);
      final line = o.items.single;
      expect(line.pendingQty, 2);
      expect(line.netRate, 28.5);
      expect(line.actualQty, 90);
      expect(line.shortage, isFalse);
      expect(o.netTotal, 85.5);
      expect(o.grandTotal, 104.31);
      expect(o.perDelivered, 33.33);
    });

    test('la merce spedita esce dal magazzino in pezzi e il DDT prende il numero', () async {
      final line = (await selling.salesOrder(so1)).items.single;
      final note = await selling.ship(so1, [ShipLine(itemCode: 'LENTI-GIORN', qty: 1, uom: 'Conf', orderLine: line.id)],
          shipment: const Shipment(transportBy: 'Vettore', carrier: 'Corriere Espresso', packages: 1));

      expect(note.name, 'DDT-$year-00002');
      expect(note.numbered, isTrue);
      expect(note.carrier, 'Corriere Espresso');
      expect(note.items.single.salesOrder, so1);
      expect(stock.fakeStock('LENTI-GIORN', 'Negozio'), 60);
      expect((await selling.salesOrder(so1)).items.single.deliveredQty, 2);

      // ne manca una: due sono troppe
      expect(
        () => selling.ship(so1, [ShipLine(itemCode: 'LENTI-GIORN', qty: 2, orderLine: line.id)]),
        throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('restano da consegnare 1'))),
      );
      await selling.ship(so1, [ShipLine(itemCode: 'LENTI-GIORN', qty: 1, orderLine: line.id)]);
      expect((await selling.salesOrder(so1)).status, SalesOrderStatus.toBill);
      expect((await selling.deliveryNotes(filter: DeliveryNoteFilter.toBill)).length, 3);
    });

    test('non si spedisce più della giacenza', () async {
      final o = await selling.salesOrder(so2);
      final glasses = o.items.firstWhere((l) => l.itemCode == 'OCC-SOLE-01');
      stock.fakeMove('OCC-SOLE-01', 'Negozio', -5, document: 'prova');
      expect(
        () => selling.ship(so2, [ShipLine(itemCode: 'OCC-SOLE-01', qty: 2, orderLine: glasses.id)]),
        throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('ci sono solo 1'))),
      );
    });

    test('la bozza confermata diventa da consegnare', () async {
      final o = await selling.confirmSalesOrder(so3);
      expect(o.status, SalesOrderStatus.toDeliverAndBill);
      expect(() => selling.confirmSalesOrder(so3), throwsA(isA<ValidationException>()));
    });

    test('clienti: ricerca e scheda', () async {
      expect((await selling.customers(query: 'bergamo')).single.customerName, 'Centro Vista Bergamo Srl');
      final c = await selling.customer('CLI-00001');
      expect(c.place, '20121 Milano (MI)');
      expect((await selling.customers()).first.openOrders, 1);
    });
  });

  Widget app() => ProviderScope(
        overrides: [
          stockRepositoryProvider.overrideWithValue(stock),
          sellingRepositoryProvider.overrideWithValue(selling),
        ],
        child: MaterialApp.router(
          locale: const Locale('it'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          routerConfig: GoRouter(routes: [
            GoRoute(
              path: '/',
              builder: (_, _) => const SellingScreen(),
              routes: [
                GoRoute(
                  path: 'manage/stock/selling/order/:name',
                  builder: (_, state) => SalesOrderScreen(name: state.pathParameters['name']!),
                  routes: [
                    GoRoute(
                      path: 'ship',
                      builder: (_, state) => ShipGoodsScreen(order: state.pathParameters['name']!),
                    ),
                  ],
                ),
                GoRoute(
                  path: 'manage/stock/selling/ddt/:name',
                  builder: (_, state) => DeliveryNoteScreen(name: state.pathParameters['name']!),
                ),
                GoRoute(
                  path: 'manage/stock/selling/customer/:name',
                  builder: (_, state) => CustomerScreen(name: state.pathParameters['name']!),
                ),
              ],
            ),
          ]),
        ),
      );

  testWidgets('dall\'ordine in ritardo si prepara e si spedisce con il DDT', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();

    expect(find.text('Studio Optometrico Verdi Snc'), findsOneWidget);
    expect(find.text('In ritardo'), findsWidgets);
    await tester.tap(find.text('Studio Optometrico Verdi Snc'));
    await tester.pumpAndSettle();

    expect(find.text('La data di consegna è passata: il cliente aspetta la merce.'), findsOneWidget);
    expect(find.text('consegnati 1 di 3'), findsOneWidget);
    await tester.tap(find.byKey(const Key('ship-goods')));
    await tester.pumpAndSettle();

    // parte da quello che manca: 2 confezioni; si azzera e se ne preleva 1
    expect(tester.widget<Text>(find.byKey(const Key('qty-LENTI-GIORN'))).data, '2');
    await tester.tap(find.byKey(const Key('reset-quantities')));
    await tester.pumpAndSettle();
    expect(tester.widget<FilledButton>(find.byKey(const Key('confirm-shipment'))).onPressed, isNull);
    await tester.tap(find.byTooltip('Aumenta'));
    await tester.pumpAndSettle();
    expect(tester.widget<Text>(find.byKey(const Key('qty-LENTI-GIORN'))).data, '1');

    // trasporto a cura del vettore, 2 colli
    await tester.ensureVisible(find.byKey(const Key('transport-by')));
    await tester.tap(find.descendant(of: find.byKey(const Key('transport-by')), matching: find.text('Vettore')));
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.byKey(const Key('carrier')));
    await tester.enterText(find.byKey(const Key('carrier')), 'Corriere Espresso');
    await tester.ensureVisible(find.byKey(const Key('packages')));
    await tester.enterText(find.byKey(const Key('packages')), '2');
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('confirm-shipment')));
    await tester.pumpAndSettle();
    await tester.tap(find.descendant(of: find.byType(AlertDialog), matching: find.byType(FilledButton)));
    await tester.pumpAndSettle();

    // si apre il DDT emesso
    expect(find.text('DDT DDT-$year-00002 emesso'), findsOneWidget);
    expect(find.textContaining('DDT n. DDT-$year-00002'), findsOneWidget);
    expect(find.text('Corriere Espresso'), findsOneWidget);
    expect(find.text('Vettore'), findsWidgets);
    expect(find.text('1 Conf'), findsOneWidget);
    expect(stock.fakeStock('LENTI-GIORN', 'Negozio'), 60);
  });

  testWidgets('la bozza si conferma dalla sua scheda', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bozze'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Laura Neri'));
    await tester.pumpAndSettle();

    expect(find.text("È una bozza: confermala quando il cliente conferma l'ordine."), findsOneWidget);
    await tester.tap(find.byKey(const Key('confirm-sales-order')));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, "Conferma l'ordine"));
    await tester.pumpAndSettle();

    expect(find.text('Ordine $so3 confermato'), findsOneWidget);
    expect(find.byKey(const Key('ship-goods')), findsOneWidget);
  });

  testWidgets('elenco dei DDT e scheda del cliente', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('DDT'));
    await tester.pumpAndSettle();
    expect(find.text('Da fatturare'), findsWidgets);
    await tester.tap(find.byKey(Key('delivery-note-DDT-$year-00001')));
    await tester.pumpAndSettle();
    expect(find.textContaining('DDT n. DDT-$year-00001'), findsOneWidget);
    expect(find.text(so1), findsOneWidget);
    expect(find.text('Lenti a contatto giornaliere'), findsOneWidget);

    await tester.tap(find.text('Cliente'));
    await tester.pumpAndSettle();
    expect(find.text('30 gg data fattura fine mese'), findsOneWidget);
    expect(find.text('M5UXCR1'), findsOneWidget);
    expect(find.text('5 %'), findsOneWidget);
    expect(find.text(so1), findsOneWidget);
  });

  testWidgets('clienti: ricerca', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Clienti'));
    await tester.pumpAndSettle();
    expect(find.text('Laura Neri'), findsOneWidget);
    expect(find.text('1 da consegnare'), findsNWidgets(2));
    await tester.enterText(find.byKey(const Key('search-customers')), 'bergamo');
    await tester.pumpAndSettle();
    expect(find.text('Centro Vista Bergamo Srl'), findsOneWidget);
    expect(find.text('Laura Neri'), findsNothing);
  });
}
