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
/// codice 8000000000017), astuccio (esaurito).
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
