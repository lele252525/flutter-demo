import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/features/customer/profile/profile_view_model.dart';

/// Profilo del cliente (MVP: lingua, registrazione, eliminazione account).
class CustomerProfileScreen extends ConsumerWidget {
  const CustomerProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final tenantName = ref.watch(sessionProvider.select((s) => s?.tenant.name)) ?? '';

    return ListView(
      children: [
        ListTile(
          leading: const Icon(Icons.storefront),
          title: Text(tenantName),
          subtitle: Text(l10n.currentStore),
        ),
        const Divider(),
        ListTile(
          leading: const Icon(Icons.swap_horiz),
          title: Text(l10n.changeStore),
          onTap: () => ref.read(customerProfileViewModelProvider.notifier).leaveStore(),
        ),
      ],
    );
  }
}
