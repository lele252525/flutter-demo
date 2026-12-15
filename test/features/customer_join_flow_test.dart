import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/app.dart';

/// Test "end to end" della demo: il cliente inserisce il codice e vede il
/// suo negozio. I test girano in inglese (lingua predefinita dei test Flutter).
void main() {
  Future<void> joinWithCode(WidgetTester tester, String code) async {
    await tester.pumpWidget(const ProviderScope(child: App()));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), code);
    await tester.tap(find.byType(FilledButton));
    await tester.pump(); // parte il caricamento
    await tester.pump(const Duration(seconds: 1)); // risposta del negozio
    await tester.pump(); // il router porta alla vetrina
    await tester.pump(const Duration(seconds: 1)); // arrivano i prodotti
    await tester.pumpAndSettle();
  }

  testWidgets('con OTTICAROSSI il cliente vede la vetrina di Ottica Rossi', (tester) async {
    await joinWithCode(tester, 'otticarossi');

    expect(find.text('Ottica Rossi'), findsOneWidget); // titolo in alto
    expect(find.text('Sunglasses'), findsOneWidget); // nome in inglese
    expect(find.text('Lenti a contatto mensili'), findsOneWidget); // fallback italiano
    expect(find.text('Titanium frame'), findsNothing); // prodotto nascosto
    expect(find.text('Promotions'), findsOneWidget); // modulo promozioni attivo
  });

  testWidgets('con BOUTIQUEANNA cambia negozio e niente promozioni', (tester) async {
    await joinWithCode(tester, 'BOUTIQUEANNA');

    expect(find.text('Boutique Anna'), findsOneWidget);
    expect(find.text('Leather bag'), findsOneWidget);
    expect(find.text('Promotions'), findsNothing);
  });

  testWidgets('con un codice sbagliato mostra un errore', (tester) async {
    await tester.pumpWidget(const ProviderScope(child: App()));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), 'PIZZERIA');
    await tester.tap(find.byType(FilledButton));
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    await tester.pumpAndSettle();

    expect(find.text('No store found with this code'), findsOneWidget);
  });
}
