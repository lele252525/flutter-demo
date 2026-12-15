import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/widgets/coming_soon.dart';

/// Scansione del QR code del negozio (MVP: pacchetto mobile_scanner).
class ScanQrScreen extends StatelessWidget {
  const ScanQrScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final title = AppLocalizations.of(context).scanQrTitle;
    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: ComingSoon(title: title),
    );
  }
}
