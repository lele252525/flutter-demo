import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/widgets/coming_soon.dart';

/// Gestione delle promozioni e invio delle notifiche (MVP).
class MerchantPromotionsScreen extends StatelessWidget {
  const MerchantPromotionsScreen({super.key});

  @override
  Widget build(BuildContext context) =>
      ComingSoon(title: AppLocalizations.of(context).navPromotions);
}
