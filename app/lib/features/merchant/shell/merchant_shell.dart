import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Struttura comune dell'area commerciante.
/// La voce "Negozio" compare solo al titolare.
class MerchantShell extends ConsumerWidget {
  const MerchantShell({super.key, required this.navigationShell});

  final StatefulNavigationShell navigationShell;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final session = ref.watch(sessionProvider);
    final tenant = session?.tenant;
    final isOwner = session?.role == UserRole.owner;

    // "branch" = posizione del ramo nel router
    // (0 catalogo, 1 promozioni, 2 negozio, 3 profilo)
    final items = [
      (branch: 0, icon: Icons.inventory_2_outlined, label: l10n.navCatalog),
      if (tenant?.hasModule(TenantModules.promotions) ?? false)
        (branch: 1, icon: Icons.campaign_outlined, label: l10n.navPromotions),
      if (isOwner) (branch: 2, icon: Icons.store_outlined, label: l10n.navStore),
      (branch: 3, icon: Icons.person_outline, label: l10n.navProfile),
    ];
    final selectedIndex = items.indexWhere((item) => item.branch == navigationShell.currentIndex);

    return Scaffold(
      appBar: AppBar(
        title: Text(tenant?.name ?? ''),
        actions: [
          IconButton(
            tooltip: l10n.customerPreview,
            icon: const Icon(Icons.visibility_outlined),
            onPressed: () => context.go(Routes.shopCatalog),
          ),
        ],
      ),
      body: navigationShell,
      bottomNavigationBar: NavigationBar(
        selectedIndex: selectedIndex < 0 ? 0 : selectedIndex,
        onDestinationSelected: (index) => navigationShell.goBranch(
          items[index].branch,
          initialLocation: items[index].branch == navigationShell.currentIndex,
        ),
        destinations: [
          for (final item in items)
            NavigationDestination(icon: Icon(item.icon), label: item.label),
        ],
      ),
    );
  }
}
