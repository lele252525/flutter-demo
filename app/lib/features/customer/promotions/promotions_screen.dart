import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/widgets/coming_soon.dart';

/// Promozioni in corso viste dal cliente (MVP).
class CustomerPromotionsScreen extends StatelessWidget {
  const CustomerPromotionsScreen({super.key});

  @override
  Widget build(BuildContext context) =>
      ComingSoon(title: AppLocalizations.of(context).navPromotions);
}
