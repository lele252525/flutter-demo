import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/widgets/coming_soon.dart';

/// Elenco commessi e inviti (MVP). Solo per il titolare.
class StaffScreen extends StatelessWidget {
  const StaffScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final title = AppLocalizations.of(context).staffTitle;
    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: ComingSoon(title: title),
    );
  }
}
