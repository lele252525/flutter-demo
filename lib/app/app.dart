import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/router.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/app/theme.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';

/// Radice dell'app: collega router, tema del negozio e traduzioni.
class App extends ConsumerWidget {
  const App({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final router = ref.watch(routerProvider);
    // Quando cambia il negozio attivo, cambia il tema di tutta l'app.
    final tenant = ref.watch(sessionProvider.select((session) => session?.tenant));

    return MaterialApp.router(
      onGenerateTitle: (context) => AppLocalizations.of(context).appTitle,
      theme: buildTheme(tenant),
      routerConfig: router,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      debugShowCheckedModeBanner: false,
    );
  }
}
