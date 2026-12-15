import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/features/merchant/profile/profile_view_model.dart';

class MerchantProfileScreen extends ConsumerWidget {
  const MerchantProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final session = ref.watch(sessionProvider);
    final roleLabel = switch (session?.role) {
      UserRole.owner => l10n.roleOwner,
      UserRole.staff => l10n.roleStaff,
      UserRole.customer || null => l10n.roleCustomer,
    };

    return ListView(
      children: [
        ListTile(
          leading: const Icon(Icons.badge_outlined),
          title: Text(session?.tenant.name ?? ''),
          subtitle: Text(roleLabel),
        ),
        const Divider(),
        ListTile(
          leading: const Icon(Icons.visibility_outlined),
          title: Text(l10n.customerPreview),
          onTap: () => context.go(Routes.shopCatalog),
        ),
        ListTile(
          leading: const Icon(Icons.logout),
          title: Text(l10n.logout),
          onTap: () => ref.read(merchantProfileViewModelProvider.notifier).signOut(),
        ),
      ],
    );
  }
}
