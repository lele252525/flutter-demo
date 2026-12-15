import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/app.dart';
import 'package:app_negozi/app/session.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // ProviderContainer è il "contenitore" di Riverpod: come l'ApplicationContext
  // di Spring, crea e tiene in vita i provider (ViewModel, repository, servizi).
  // Lo creiamo prima di disegnare l'app per recuperare l'accesso salvato:
  // così l'app si apre direttamente nel negozio, senza passare dal benvenuto.
  final container = ProviderContainer();
  await container.read(sessionProvider.notifier).restore();

  runApp(UncontrolledProviderScope(container: container, child: const App()));
}
