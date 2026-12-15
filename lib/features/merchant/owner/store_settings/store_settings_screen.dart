import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';

/// Impostazioni del negozio: logo, colori, moduli, QR code, staff.
/// Solo per il titolare (il router blocca gli altri ruoli).
class StoreSettingsScreen extends StatelessWidget {
  const StoreSettingsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return ListView(
      children: [
        ListTile(
          leading: const Icon(Icons.palette_outlined),
          title: Text(l10n.storeSettingsTitle),
          subtitle: Text(l10n.comingSoon),
        ),
        ListTile(
          leading: const Icon(Icons.group_outlined),
          title: Text(l10n.staffTitle),
          trailing: const Icon(Icons.chevron_right),
          onTap: () => context.go(Routes.manageStaff),
        ),
      ],
    );
  }
}
