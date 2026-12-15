import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/app.dart';

void main() {
  // ProviderScope è il "contenitore" di Riverpod: come l'ApplicationContext di
  // Spring, crea e tiene in vita i provider (ViewModel, repository, servizi).
  runApp(const ProviderScope(child: App()));
}
