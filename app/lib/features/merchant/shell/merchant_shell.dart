import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Rami del router visibili al commerciante, nell'ordine del menu
/// (0 catalogo, 4 magazzino, 1 promozioni, 2 negozio solo titolare, 3 profilo).
/// Il numero del ramo è la sua posizione nel router: il magazzino è arrivato
/// per ultimo (4), ma nel menu sta subito dopo il catalogo.
List<int> merchantBranches(Session? session) => [
      0,
      4,
      if (session?.tenant.hasModule(TenantModules.promotions) ?? false) 1,
      if (session?.role == UserRole.owner) 2,
      3,
    ];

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

    // "branch" = posizione del ramo nel router
    // (0 catalogo, 1 promozioni, 2 negozio, 3 profilo, 4 magazzino)
    final items = [
      for (final branch in merchantBranches(session))
        switch (branch) {
          0 => (branch: 0, icon: Icons.inventory_2_outlined, label: l10n.navCatalog),
          1 => (branch: 1, icon: Icons.campaign_outlined, label: l10n.navPromotions),
          2 => (branch: 2, icon: Icons.store_outlined, label: l10n.navStore),
          4 => (branch: 4, icon: Icons.warehouse_outlined, label: l10n.navStock),
          _ => (branch: 3, icon: Icons.person_outline, label: l10n.navProfile),
        },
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
