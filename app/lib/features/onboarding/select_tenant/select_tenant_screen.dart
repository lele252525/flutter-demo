import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/widgets/coming_soon.dart';

/// Scelta del negozio per chi ne ha più di uno (MVP).
class SelectTenantScreen extends StatelessWidget {
  const SelectTenantScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final title = AppLocalizations.of(context).selectTenantTitle;
    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: ComingSoon(title: title),
    );
  }
}
