import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_providers.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_screen.dart';

/// Scheda di un fornitore: contatti, condizioni, articoli con i prezzi e ordini.
/// Si modifica dal gestionale web.
class SupplierScreen extends ConsumerWidget {
  const SupplierScreen({super.key, required this.name});

  final String name;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final supplier = ref.watch(supplierProvider(name));
    return Scaffold(
      appBar: AppBar(title: Text(supplier.value?.supplierName ?? name)),
      body: supplier.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(supplierProvider(name))),
        data: (s) => _SupplierBody(supplier: s),
      ),
    );
  }
}

class _SupplierBody extends ConsumerWidget {
  const _SupplierBody({required this.supplier});

  final Supplier supplier;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final s = supplier;
    final items = ref.watch(supplierItemsProvider(s.name));
    final orders = ref.watch(supplierOrdersProvider(s.name));
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      children: [
        Text(s.supplierName, style: theme.textTheme.titleLarge),
        Text(s.name, style: theme.textTheme.bodySmall),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: 6,
              children: [
                if (s.taxId != null) _Row(icon: Icons.badge_outlined, text: '${l10n.taxIdLabel} ${s.taxId}'),
                _Row(icon: Icons.payments_outlined, text: '${l10n.paymentTermsLabel}: ${s.paymentTerms}'),
                if (s.leadTimeDays > 0)
                  _Row(icon: Icons.schedule, text: l10n.leadTimeDays(s.leadTimeDays)),
                if (s.addressLine != null || s.city != null)
                  _Row(icon: Icons.place_outlined, text: [if (s.addressLine != null) s.addressLine!, s.place].join(', ')),
                if (s.phone != null) _Row(icon: Icons.phone_outlined, text: s.phone!),
                if (s.email != null) _Row(icon: Icons.mail_outline, text: s.email!),
                if (s.contactPerson != null) _Row(icon: Icons.person_outline, text: '${l10n.contactLabel}: ${s.contactPerson}'),
                if (s.notes != null) Text(s.notes!, style: theme.textTheme.bodySmall),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Text(l10n.supplierItemsTitle, style: theme.textTheme.titleMedium),
        ...items.when(
          loading: () => [const LinearProgressIndicator()],
          error: (error, _) => [ErrorView(error: error, onRetry: () => ref.invalidate(supplierItemsProvider(s.name)))],
          data: (rows) => rows.isEmpty
              ? [Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(l10n.noSupplierItems))]
              : [
                  for (final i in rows)
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      title: Text(i.itemName),
                      subtitle: Text([
                        i.itemCode,
                        if (i.supplierPartNo != null) l10n.supplierCode(i.supplierPartNo!),
                        if (i.lastPurchaseRate != null)
                          l10n.lastPaid('${formatPrice(i.lastPurchaseRate!, locale)} / ${i.stockUom}'),
                      ].join(' · ')),
                      trailing: i.price == null
                          ? null
                          : Text('${formatPrice(i.price!, locale)} / ${i.uom ?? i.stockUom}',
                              style: theme.textTheme.titleSmall),
                      onTap: () => context.push(Routes.stockItem(i.itemCode)),
                    ),
                ],
        ),
        const SizedBox(height: 16),
        Text(l10n.supplierOrdersTitle, style: theme.textTheme.titleMedium),
        ...orders.when(
          loading: () => [const LinearProgressIndicator()],
          error: (error, _) => [ErrorView(error: error, onRetry: () => ref.invalidate(supplierOrdersProvider(s.name)))],
          data: (rows) => rows.isEmpty
              ? [Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(l10n.noPurchaseOrders))]
              : [for (final o in rows) PurchaseOrderTile(order: o, showSupplier: false)],
        ),
      ],
    );
  }
}

class _Row extends StatelessWidget {
  const _Row({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) => Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 18),
          const SizedBox(width: 8),
          Expanded(child: Text(text)),
        ],
      );
}
