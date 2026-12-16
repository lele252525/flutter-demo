import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/stock/receipt/receipt_screen.dart';
import 'package:app_negozi/features/merchant/stock/receipt/receipt_view_model.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';
import 'package:app_negozi/features/merchant/stock/stock_screen.dart';

/// Magazzino nell'app, con il magazzino finto (niente server).
/// Dati finti: occhiali (6 Pz, codice 8001234567897), lenti (scatola "Conf" da 30,
/// codice 8000000000017, sottoscorta), astuccio (esaurito), collirio a lotti (LOT-A1
/// scade fra 12 giorni), cuffie con numeri di serie, montatura modello con due varianti.
void main() {
  group('ViewModel del carico', () {
    late ProviderContainer container;
    late FakeStockRepository repository;

    setUp(() {
      repository = FakeStockRepository(delay: Duration.zero);
      container = ProviderContainer(overrides: [stockRepositoryProvider.overrideWithValue(repository)]);
    });
    tearDown(() => container.dispose());

    ReceiptViewModel viewModel() => container.read(receiptViewModelProvider.notifier);
    ReceiptState state() => container.read(receiptViewModelProvider);

    test('lo stesso codice letto due volte fa salire la quantità', () async {
      container.listen(receiptViewModelProvider, (_, _) {}); // tiene vivo il provider autoDispose
      await viewModel().addBarcode('8001234567897');
      await viewModel().addBarcode('8001234567897');

      expect(state().lines, hasLength(1));
      expect(state().lines.single.quantity, 2);
      expect(state().lines.single.uom, 'Pz');
    });

    test('il codice della scatola aggiunge una confezione, non un pezzo', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      await viewModel().addBarcode('8000000000017');

      expect(state().lines.single.uom, 'Conf');
      expect(state().lines.single.units, ['Pz', 'Conf']);
    });

    test('codice sconosciuto: niente righe', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      expect(await viewModel().addBarcode('123'), isNull);
      expect(state().lines, isEmpty);
    });

    test('conferma: la giacenza sale e il modulo si svuota', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      await viewModel().addItemCode('ASTUCCIO');
      viewModel().setQuantity(0, 10);
      viewModel().setUnitCost(0, 2);
      await viewModel().addBarcode('8000000000017'); // 1 scatola da 30 lenti

      final result = await viewModel().submit(fallbackWarehouse: const Warehouse('Negozio'));

      expect(result.number, startsWith('MAT-STE-'));
      expect(result.total, closeTo(10 * 2 + 30 * 11, 0.001));
      expect(state().lines, isEmpty);
      final items = await container.read(stockItemsProvider('').future);
      expect(items.firstWhere((i) => i.code == 'ASTUCCIO').quantity, 10);
      expect(items.firstWhere((i) => i.code == 'LENTI-GIORN').quantity, 390 + 30);
    });

    test('un modello non si carica: torna la scheda per scegliere la variante', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      final item = await viewModel().addItemCode('MONT');

      expect(item.isTemplate, isTrue);
      expect(item.variants.map((v) => v.code), ['MONT-NER', 'MONT-BLU']);
      expect(state().lines, isEmpty);
    });

    test('lotto e scadenza sulla riga; con il lotto scelto lo stesso articolo va su una riga nuova', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      await viewModel().addItemCode('COLLIRIO');
      viewModel().setBatch(0, 'LOT-C3');
      viewModel().setExpiry(0, DateTime(2027, 5, 1));
      await viewModel().addBarcode('8000000000024'); // ancora il collirio

      expect(state().lines, hasLength(2));
      expect(state().lines[1].batchNo, 'LOT-C3');
      expect(state().lines[1].toJson()['expiry_date'], '2027-05-01');
      expect(state().lines[0].batchNo, isNull);
      expect(state().lines[0].id, isNot(state().lines[1].id));
    });

    test('numeri di serie: la quantità segue i pezzi, niente doppioni', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      await viewModel().addItemCode('CUFFIE-BT');
      final line = state().lines.single;
      expect(line.quantity, 0); // si parte da zero: ogni numero letto è un pezzo

      expect(viewModel().addSerial(line.id, 'CB-0003'), isTrue);
      expect(viewModel().addSerial(line.id, ' CB-0004 '), isTrue);
      expect(viewModel().addSerial(line.id, 'CB-0003'), isFalse);
      expect(state().lines.single.serials, ['CB-0003', 'CB-0004']);
      expect(state().lines.single.quantity, 2);

      viewModel().removeSerial(line.id, 'CB-0003');
      expect(state().lines.single.quantity, 1);

      final result = await viewModel().submit(fallbackWarehouse: const Warehouse('Negozio'));
      expect(result.number, startsWith('MAT-STE-'));
      final detail = await repository.item('CUFFIE-BT');
      expect(detail.serialNos.map((s) => s.serial), containsAll(['CB-0001', 'CB-0002', 'CB-0004']));
    });

    test('un numero di serie già in magazzino: il messaggio arriva e le righe restano', () async {
      container.listen(receiptViewModelProvider, (_, _) {});
      await viewModel().addItemCode('CUFFIE-BT');
      viewModel().addSerial(state().lines.single.id, 'CB-0001');

      await expectLater(
        viewModel().submit(fallbackWarehouse: const Warehouse('Negozio')),
        throwsA(isA<Exception>()),
      );
      expect(state().lines, hasLength(1));
      expect(state().saving, isFalse);
    });
  });

  group('Magazzino finto: filtri e scadenze', () {
    test('sottoscorta, in scadenza e modelli', () async {
      final repository = FakeStockRepository(delay: Duration.zero, now: () => DateTime(2026, 12, 16, 10));
      final below = await repository.searchItems(filter: StockFilter.belowReorder);
      expect(below.map((i) => i.code), ['LENTI-GIORN']);
      final expiring = await repository.searchItems(filter: StockFilter.expiring);
      expect(expiring.map((i) => i.code), ['COLLIRIO']);
      final templates = await repository.searchItems(filter: StockFilter.templates);
      expect(templates.single.quantity, 5); // somma delle varianti
      expect(templates.single.variantCount, 2);

      final batches = await repository.expiringBatches();
      expect(batches.single.batchNo, 'LOT-A1');
      expect(batches.single.daysToExpiry, 12);
    });
  });

  Widget app(Widget home, FakeStockRepository repository) => ProviderScope(
        overrides: [stockRepositoryProvider.overrideWithValue(repository)],
        child: MaterialApp.router(
          locale: const Locale('it'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          routerConfig: GoRouter(routes: [
            GoRoute(
              path: '/',
              builder: (context, _) => Scaffold(body: home),
              routes: [
                GoRoute(path: 'manage/stock/receipt', builder: (_, state) => ReceiptScreen(initialItem: state.uri.queryParameters['item'])),
                GoRoute(path: 'manage/stock/item/:code', builder: (_, state) => Text('scheda ${state.pathParameters['code']}')),
              ],
            ),
          ]),
        ),
      );

  testWidgets('magazzino: elenco con giacenze, esauriti e ricerca', (tester) async {
    await tester.pumpWidget(app(const StockScreen(), FakeStockRepository(delay: Duration.zero)));
    await tester.pumpAndSettle();

    expect(find.text('Occhiali da sole Aviator'), findsOneWidget);
    expect(find.text('390 Pz'), findsOneWidget); // lenti: 90 in negozio + 300 in magazzino
    expect(find.text('Esaurito'), findsOneWidget); // astuccio

    await tester.enterText(find.byType(TextField), 'lenti');
    await tester.pump(const Duration(milliseconds: 400)); // attesa della ricerca
    await tester.pumpAndSettle();
    expect(find.text('Occhiali da sole Aviator'), findsNothing);
    expect(find.text('Lenti a contatto giornaliere'), findsOneWidget);

    await tester.tap(find.text('Lenti a contatto giornaliere'));
    await tester.pumpAndSettle();
    expect(find.text('scheda LENTI-GIORN'), findsOneWidget);
  });

  testWidgets('filtri: sottoscorta e lotti in scadenza', (tester) async {
    await tester.pumpWidget(app(const StockScreen(), FakeStockRepository(delay: Duration.zero)));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Sottoscorta').first);
    await tester.pumpAndSettle();
    expect(find.text('Lenti a contatto giornaliere'), findsOneWidget);
    expect(find.text('Occhiali da sole Aviator'), findsNothing);

    await tester.tap(find.text('In scadenza'));
    await tester.pumpAndSettle();
    expect(find.text('Collirio idratante'), findsOneWidget);
    expect(find.text('Lotto LOT-A1 · Negozio'), findsOneWidget);
    expect(find.text('fra 12 giorni'), findsOneWidget);
    expect(find.textContaining('LOT-B2'), findsNothing); // scade fra 200 giorni
  });

  testWidgets('carico di un modello: si sceglie la variante', (tester) async {
    await tester.pumpWidget(app(const StockScreen(), FakeStockRepository(delay: Duration.zero)));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Carica merce'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Cerca articolo'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField).last, 'montatura');
    await tester.pumpAndSettle();
    await tester.tap(find.text('Montatura Classic').last);
    await tester.pumpAndSettle();

    expect(find.text('Scegli la variante'), findsOneWidget);
    await tester.tap(find.text('Montatura Classic - Blu'));
    await tester.pumpAndSettle();
    expect(find.text('MONT-BLU'), findsOneWidget); // la riga del carico
    expect(find.text('Conferma carico (1 riga)'), findsOneWidget);
  });

  testWidgets('carico dalla schermata: quantità con +, conferma, giacenza aggiornata', (tester) async {
    final repository = FakeStockRepository(delay: Duration.zero);
    await tester.pumpWidget(app(const StockScreen(), repository));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Carica merce'));
    await tester.pumpAndSettle();
    expect(find.text('Carico merce'), findsOneWidget);
    expect(find.text('Conferma carico (0 righe)'), findsOneWidget); // plurale: 0 righe

    // si aggiunge l'astuccio dalla ricerca
    await tester.tap(find.text('Cerca articolo'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Astuccio rigido').last);
    await tester.pumpAndSettle();
    // due tocchi rapidi, senza ridisegno in mezzo: devono contare tutti e due
    await tester.tap(find.byIcon(Icons.add));
    await tester.tap(find.byIcon(Icons.add));
    await tester.pump();
    expect(find.text('3'), findsOneWidget); // quantità nel campo

    await tester.tap(find.text('Conferma carico (1 riga)'));
    await tester.pumpAndSettle();

    expect(find.textContaining('registrato'), findsOneWidget); // avviso con il numero del carico
    expect(find.text('Carico merce'), findsNothing); // si torna all'elenco
    expect(find.text('3 Pz'), findsOneWidget); // l'astuccio non è più esaurito
    expect(find.text('Esaurito'), findsNothing);
  });

  testWidgets('uscire da un carico non confermato chiede conferma', (tester) async {
    await tester.pumpWidget(app(const StockScreen(), FakeStockRepository(delay: Duration.zero)));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Carica merce'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Cerca articolo'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Astuccio rigido').last);
    await tester.pumpAndSettle();

    await tester.binding.handlePopRoute(); // tasto "indietro" di Android
    await tester.pumpAndSettle();
    expect(find.text('Uscire senza registrare?'), findsOneWidget);
    await tester.tap(find.text('Esci'));
    await tester.pumpAndSettle();
    expect(find.text('Carico merce'), findsNothing);
  });
}
