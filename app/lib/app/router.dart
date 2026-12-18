import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/widgets/swipe_branches.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/features/customer/catalog/catalog_screen.dart';
import 'package:app_negozi/features/customer/profile/profile_screen.dart';
import 'package:app_negozi/features/customer/promotions/promotions_screen.dart';
import 'package:app_negozi/features/customer/shell/customer_shell.dart';
import 'package:app_negozi/features/merchant/catalog/catalog_screen.dart';
import 'package:app_negozi/features/merchant/owner/staff/staff_screen.dart';
import 'package:app_negozi/features/merchant/owner/store_settings/store_settings_screen.dart';
import 'package:app_negozi/features/merchant/profile/profile_screen.dart';
import 'package:app_negozi/features/merchant/production/bom_screen.dart';
import 'package:app_negozi/features/merchant/production/production_screen.dart';
import 'package:app_negozi/features/merchant/production/work_order_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/purchase_order_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/receive_goods_screen.dart';
import 'package:app_negozi/features/merchant/purchasing/supplier_screen.dart';
import 'package:app_negozi/features/merchant/selling/customer_screen.dart';
import 'package:app_negozi/features/merchant/selling/delivery_note_screen.dart';
import 'package:app_negozi/features/merchant/selling/sales_order_screen.dart';
import 'package:app_negozi/features/merchant/selling/selling_screen.dart';
import 'package:app_negozi/features/merchant/selling/ship_goods_screen.dart';
import 'package:app_negozi/features/merchant/promotions/promotions_screen.dart';
import 'package:app_negozi/features/merchant/shell/merchant_shell.dart';
import 'package:app_negozi/features/merchant/stock/item_detail_screen.dart';
import 'package:app_negozi/features/merchant/stock/receipt/receipt_screen.dart';
import 'package:app_negozi/features/merchant/stock/stock_screen.dart';
import 'package:app_negozi/features/onboarding/login/login_screen.dart';
import 'package:app_negozi/features/onboarding/scan_qr/scan_qr_screen.dart';
import 'package:app_negozi/features/onboarding/select_tenant/select_tenant_screen.dart';
import 'package:app_negozi/features/onboarding/welcome/welcome_screen.dart';

/// Decide dove può stare l'utente in base alla sessione e al ruolo
/// (≈ un filtro di sicurezza / interceptor in Spring).
/// Restituisce il percorso verso cui reindirizzare, oppure null per restare.
String? appRedirect(Session? session, String location, {bool needsPassword = false}) {
  final isOnboarding = location.startsWith(Routes.welcome) || location == Routes.login;

  // Accesso del commerciante scaduto (30 giorni): si resta sul login finché
  // non ridigita la password o sceglie "Torna all'inizio".
  if (session == null && needsPassword) return location == Routes.login ? null : Routes.login;

  // Nessuno è entrato: si può stare solo nell'onboarding.
  if (session == null) return isOnboarding ? null : Routes.welcome;

  final home = session.role.isMerchant ? Routes.manageCatalog : Routes.shopCatalog;

  // Già entrato: niente onboarding, si va alla propria area.
  if (isOnboarding || location == Routes.selectTenant) return home;

  // I clienti non possono aprire l'area commerciante.
  if (location.startsWith('/manage') && !session.role.isMerchant) return Routes.shopCatalog;

  // Le impostazioni del negozio e lo staff sono solo per il titolare.
  if (location.startsWith(Routes.manageStore) && session.role != UserRole.owner) {
    return Routes.manageCatalog;
  }

  // Titolare e staff possono aprire l'area cliente: è l'"anteprima cliente".
  return null;
}

/// Il navigatore principale, sopra il menu in basso: le schermate figlie che lo
/// indicano come `parentNavigatorKey` si aprono a tutto schermo.
final _rootNavigatorKey = GlobalKey<NavigatorState>();

final routerProvider = Provider<GoRouter>((ref) {
  // Avvisa il router quando la sessione cambia, così riesegue appRedirect.
  final sessionChanges = ValueNotifier<int>(0);
  ref.listen(sessionProvider, (_, _) => sessionChanges.value++);
  ref.listen(reauthProvider, (_, _) => sessionChanges.value++);
  ref.onDispose(sessionChanges.dispose);

  return GoRouter(
    navigatorKey: _rootNavigatorKey,
    initialLocation: Routes.welcome,
    refreshListenable: sessionChanges,
    redirect: (context, state) => appRedirect(
      ref.read(sessionProvider),
      state.matchedLocation,
      needsPassword: ref.read(reauthProvider) != null,
    ),
    routes: [
      // ---------- Onboarding (comune) ----------
      GoRoute(path: Routes.welcome, builder: (_, _) => const WelcomeScreen()),
      GoRoute(path: Routes.scanQr, builder: (_, _) => const ScanQrScreen()),
      GoRoute(path: Routes.login, builder: (_, _) => const LoginScreen()),
      GoRoute(path: Routes.selectTenant, builder: (_, _) => const SelectTenantScreen()),

      // ---------- Area cliente: un ramo per ogni voce del menu in basso ----------
      // Le schede stanno in un PageView: si cambiano anche con lo swipe.
      StatefulShellRoute(
        builder: (_, _, navigationShell) => CustomerShell(navigationShell: navigationShell),
        navigatorContainerBuilder: (_, navigationShell, children) => SwipeBranches(
          navigationShell: navigationShell,
          branches: customerBranches(ref.read(sessionProvider)),
          children: children,
        ),
        branches: [
          StatefulShellBranch(routes: [
            GoRoute(path: Routes.shopCatalog, builder: (_, _) => const CustomerCatalogScreen()),
          ]),
          StatefulShellBranch(routes: [
            GoRoute(path: Routes.shopPromotions, builder: (_, _) => const CustomerPromotionsScreen()),
          ]),
          StatefulShellBranch(routes: [
            GoRoute(path: Routes.shopProfile, builder: (_, _) => const CustomerProfileScreen()),
          ]),
        ],
      ),

      // ---------- Area commerciante ----------
      StatefulShellRoute(
        builder: (_, _, navigationShell) => MerchantShell(navigationShell: navigationShell),
        navigatorContainerBuilder: (_, navigationShell, children) => SwipeBranches(
          navigationShell: navigationShell,
          branches: merchantBranches(ref.read(sessionProvider)),
          children: children,
        ),
        branches: [
          StatefulShellBranch(routes: [
            GoRoute(path: Routes.manageCatalog, builder: (_, _) => const MerchantCatalogScreen()),
          ]),
          StatefulShellBranch(routes: [
            GoRoute(path: Routes.managePromotions, builder: (_, _) => const MerchantPromotionsScreen()),
          ]),
          StatefulShellBranch(routes: [
            GoRoute(
              path: Routes.manageStore,
              builder: (_, _) => const StoreSettingsScreen(),
              routes: [GoRoute(path: 'staff', builder: (_, _) => const StaffScreen())],
            ),
          ]),
          StatefulShellBranch(routes: [
            GoRoute(path: Routes.manageProfile, builder: (_, _) => const MerchantProfileScreen()),
          ]),
          // Ramo 4: magazzino. Scheda articolo e carico coprono il menu in basso.
          StatefulShellBranch(routes: [
            GoRoute(
              path: Routes.manageStock,
              builder: (_, _) => const StockScreen(),
              routes: [
                GoRoute(
                  path: 'item/:code',
                  parentNavigatorKey: _rootNavigatorKey,
                  builder: (_, state) => ItemDetailScreen(code: state.pathParameters['code']!),
                ),
                GoRoute(
                  path: 'receipt',
                  parentNavigatorKey: _rootNavigatorKey,
                  builder: (_, state) => ReceiptScreen(initialItem: state.uri.queryParameters['item']),
                ),
                // Produzione: elenco distinte e ordini, poi le schede
                GoRoute(
                  path: 'production',
                  parentNavigatorKey: _rootNavigatorKey,
                  builder: (_, _) => const ProductionScreen(),
                  routes: [
                    GoRoute(
                      path: 'bom/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => BomScreen(name: state.pathParameters['name']!),
                    ),
                    GoRoute(
                      path: 'order/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => WorkOrderScreen(name: state.pathParameters['name']!),
                    ),
                  ],
                ),
                // Acquisti: ordini, proposte e fornitori, poi le schede e il ricevimento
                GoRoute(
                  path: 'purchasing',
                  parentNavigatorKey: _rootNavigatorKey,
                  builder: (_, _) => const PurchasingScreen(),
                  routes: [
                    GoRoute(
                      path: 'order/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => PurchaseOrderScreen(name: state.pathParameters['name']!),
                      routes: [
                        GoRoute(
                          path: 'receive',
                          parentNavigatorKey: _rootNavigatorKey,
                          builder: (_, state) => ReceiveGoodsScreen(order: state.pathParameters['name']!),
                        ),
                      ],
                    ),
                    GoRoute(
                      path: 'supplier/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => SupplierScreen(name: state.pathParameters['name']!),
                    ),
                  ],
                ),
                // Vendite: ordini dei clienti, DDT e clienti, poi le schede e la spedizione
                GoRoute(
                  path: 'selling',
                  parentNavigatorKey: _rootNavigatorKey,
                  builder: (_, _) => const SellingScreen(),
                  routes: [
                    GoRoute(
                      path: 'order/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => SalesOrderScreen(name: state.pathParameters['name']!),
                      routes: [
                        GoRoute(
                          path: 'ship',
                          parentNavigatorKey: _rootNavigatorKey,
                          builder: (_, state) => ShipGoodsScreen(order: state.pathParameters['name']!),
                        ),
                      ],
                    ),
                    GoRoute(
                      path: 'ddt/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => DeliveryNoteScreen(name: state.pathParameters['name']!),
                    ),
                    GoRoute(
                      path: 'customer/:name',
                      parentNavigatorKey: _rootNavigatorKey,
                      builder: (_, state) => CustomerScreen(name: state.pathParameters['name']!),
                    ),
                  ],
                ),
              ],
            ),
          ]),
        ],
      ),
    ],
  );
});
