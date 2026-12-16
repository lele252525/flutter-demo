import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/fake/fake_manufacturing_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/manufacturing_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/production/bom_screen.dart';
import 'package:app_negozi/features/merchant/production/work_order_screen.dart';

/// Produzione nell'app, con il gestionale finto (niente server).
/// Distinta finta: occhiale da vista = 1 montatura nera (45 €, 4 in negozio)
/// + 2 lenti organiche (12 €, 10 in negozio), montaggio 20 minuti a 30 €/ora = 10 €.
/// Costo standard: 45 + 24 + 10 = 79 € al pezzo.
void main() {
  const bom = FakeManufacturingRepository.bomName;
  late FakeStockRepository stock;
  late FakeManufacturingRepository production;

  setUp(() {
    stock = FakeStockRepository(delay: Duration.zero);
    production = FakeManufacturingRepository(stock, delay: Duration.zero);
  });

  group('Gestionale finto della produzione', () {
    test('costo standard: materiali più montaggio', () async {
      final detail = await production.bom(bom);

      expect(detail.canProduce, isTrue);
      expect(detail.rows.map((r) => r.itemCode), ['MONT-NER', 'LENTE-ORG']);
      expect(detail.materialCostPerUnit, 69);
      expect(detail.labourCostPerUnit, 10);
      expect(detail.standardCost, 79);
      expect((await production.bomsOf('OCC-VISTA')).single.name, bom);
      expect(await production.bomsOf('ASTUCCIO'), isEmpty);
    });

    test('produrre scarica i componenti e carica il prodotto al costo effettivo', () async {
      final order = await production.produce(bom, 2);

      expect(order.status, WorkOrderStatus.completed);
      expect(order.materialCost, 2 * 45 + 4 * 12);
      expect(order.operatingCost, 20);
      expect(order.unitCost, 79);
      expect(order.stockEntry, startsWith('MAT-STE-'));
      expect(stock.fakeStock('MONT-NER'), 2);
      expect(stock.fakeStock('LENTE-ORG'), 6);
      expect(stock.fakeStock('OCC-VISTA'), 2);
      expect(stock.fakeCost('OCC-VISTA'), 79);
    });

    test('la bozza impegna i componenti; confermata muove il magazzino', () async {
      final draft = await production.produce(bom, 3, confirm: false);
      expect(draft.isDraft, isTrue);
      expect(stock.fakeStock('MONT-NER'), 4); // ancora niente si è mosso

      final needs = await production.requirements(bom, 2);
      final frame = needs.components.firstWhere((c) => c.itemCode == 'MONT-NER');
      expect(frame.reserved, 3);
      expect(frame.shortage, 1); // 2 servono, 4 ci sono, 3 già impegnate
      expect(needs.producible, isFalse);

      final done = await production.confirmWorkOrder(draft.name);
      expect(done.status, WorkOrderStatus.completed);
      expect(stock.fakeStock('MONT-NER'), 1);
      expect((await production.workOrders()).single.status, WorkOrderStatus.completed);
    });

    test('se manca merce non si muove niente', () async {
      expect(
        () => production.produce(bom, 5),
        throwsA(isA<ValidationException>().having((e) => e.message, 'message', contains('MONT-NER'))),
      );
      expect(stock.fakeStock('MONT-NER'), 4);
      expect(stock.fakeStock('LENTE-ORG'), 10);
      expect(await production.workOrders(), isEmpty);
    });
  });

  Widget app() => ProviderScope(
        overrides: [
          stockRepositoryProvider.overrideWithValue(stock),
          manufacturingRepositoryProvider.overrideWithValue(production),
        ],
        child: MaterialApp.router(
          locale: const Locale('it'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          routerConfig: GoRouter(routes: [
            GoRoute(
              path: '/',
              builder: (_, _) => const BomScreen(name: bom),
              routes: [
                GoRoute(
                  path: 'manage/stock/production/order/:name',
                  builder: (_, state) => WorkOrderScreen(name: state.pathParameters['name']!),
                ),
              ],
            ),
          ]),
        ),
      );

  testWidgets('dalla distinta: si vede cosa serve e si produce', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();

    expect(find.text('Occhiale da vista completo'), findsOneWidget);
    expect(find.textContaining('79,00'), findsOneWidget);
    expect(find.text('Montatura Classic - Nero'), findsOneWidget);

    await tester.tap(find.text('Produci'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('produce-quantity')), '5');
    await tester.pumpAndSettle();
    expect(find.text('mancano 1'), findsOneWidget);
    expect(tester.widget<FilledButton>(find.byKey(const Key('produce-now'))).onPressed, isNull);

    await tester.enterText(find.byKey(const Key('produce-quantity')), '2');
    await tester.pumpAndSettle();
    expect(find.text("C'è tutto: si può produrre."), findsOneWidget);
    await tester.tap(find.byKey(const Key('produce-now')));
    await tester.pumpAndSettle();

    // si apre l'ordine appena prodotto
    expect(find.text('Prodotto'), findsOneWidget);
    expect(find.text('Materiali prelevati'), findsOneWidget);
    expect(find.text('Costo effettivo al pezzo'), findsOneWidget);
    expect(stock.fakeStock('OCC-VISTA'), 2);
  });

  testWidgets('ordine in bozza: si conferma dalla sua scheda', (tester) async {
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Produci'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Crea in bozza'));
    await tester.pumpAndSettle();

    expect(find.text('Materiali impegnati'), findsOneWidget);
    expect(stock.fakeStock('MONT-NER'), 4);

    await tester.tap(find.byKey(const Key('confirm-work-order')));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'Conferma la produzione'));
    await tester.pumpAndSettle();

    expect(find.text('Materiali prelevati'), findsOneWidget);
    expect(stock.fakeStock('MONT-NER'), 3);
    expect(stock.fakeStock('OCC-VISTA'), 1);
  });
}
