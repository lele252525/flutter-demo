import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/tenant.dart';

/// Rami del router visibili al cliente, nell'ordine del menu
/// (0 vetrina, 1 promozioni, 2 profilo): dipendono dai moduli del negozio.
List<int> customerBranches(Session? session) {
  final tenant = session?.tenant;
  return [
    if (tenant?.hasModule(TenantModules.catalog) ?? false) 0,
    if (tenant?.hasModule(TenantModules.promotions) ?? false) 1,
    2,
  ];
}

/// Struttura comune dell'area cliente: barra in alto e menu in basso.
/// Le voci del menu dipendono dai moduli attivi del negozio.
class CustomerShell extends ConsumerWidget {
  const CustomerShell({super.key, required this.navigationShell});

  /// Fornito dal router: contiene la schermata del ramo selezionato.
  final StatefulNavigationShell navigationShell;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final session = ref.watch(sessionProvider);
    final tenant = session?.tenant;
    final isMerchantPreview = session?.role.isMerchant ?? false;

    // "branch" = posizione del ramo nel router (0 vetrina, 1 promozioni, 2 profilo)
    final items = [
      for (final branch in customerBranches(session))
        switch (branch) {
          0 => (branch: 0, icon: Icons.storefront, label: l10n.navShop),
          1 => (branch: 1, icon: Icons.local_offer, label: l10n.navPromotions),
          _ => (branch: 2, icon: Icons.person, label: l10n.navProfile),
        },
    ];
    final selectedIndex = items.indexWhere((item) => item.branch == navigationShell.currentIndex);

    return Scaffold(
      appBar: AppBar(
        title: Text(tenant?.name ?? ''),
        actions: [
          // Titolare e staff stanno guardando l'anteprima: possono tornare indietro.
          if (isMerchantPreview)
            TextButton.icon(
              onPressed: () => context.go(Routes.manageCatalog),
              icon: const Icon(Icons.close),
              label: Text(l10n.exitPreview),
            ),
        ],
      ),
      body: navigationShell,
      // NavigationBar richiede almeno 2 voci.
      bottomNavigationBar: items.length < 2
          ? null
          : NavigationBar(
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
