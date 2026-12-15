import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/data/models/tenant.dart';

const _defaultSeedColor = Colors.indigo;

/// Costruisce il tema dell'app a partire dal colore del negozio.
/// Senza negozio (schermata di benvenuto) usa un colore neutro.
ThemeData buildTheme(Tenant? tenant) {
  final seed = tenant == null ? _defaultSeedColor : colorFromHex(tenant.primaryColor);
  return ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: seed));
}

/// '#1E5AA8' → Color(0xFF1E5AA8)
Color colorFromHex(String hex) {
  final value = hex.replaceFirst('#', '');
  return Color(int.parse(value.length == 6 ? 'FF$value' : value, radix: 16));
}
