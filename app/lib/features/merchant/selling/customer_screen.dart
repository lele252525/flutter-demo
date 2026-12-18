import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/features/merchant/selling/sales_order_screen.dart' show SellingFact;
import 'package:app_negozi/features/merchant/selling/selling_providers.dart';
import 'package:app_negozi/features/merchant/selling/selling_screen.dart';

/// Scheda di un cliente: recapiti, condizioni di vendita, ordini e ultimi DDT.
/// Si modifica dal gestionale web.
class CustomerScreen extends ConsumerWidget {
  const CustomerScreen({super.key, required this.name});

  final String name;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final customer = ref.watch(customerProvider(name));
    return Scaffold(
      appBar: AppBar(title: Text(customer.value?.customerName ?? name)),
      body: customer.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(customerProvider(name))),
        data: (c) => _Body(customer: c),
      ),
    );
  }
}

class _Body extends ConsumerWidget {
  const _Body({required this.customer});

  final Customer customer;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final c = customer;
    final orders = ref.watch(customerOrdersProvider(c.name));
    final notes = ref.watch(customerDeliveryNotesProvider(c.name));

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      children: [
        Text(c.customerName, style: theme.textTheme.titleLarge),
        Text(
            [
              c.name,
              if (c.taxId != null) l10n.vatNumber(c.taxId!),
              if (c.fiscalCode != null) l10n.fiscalCodeShort(c.fiscalCode!),
            ].join(' · '),
            style: theme.textTheme.bodySmall),
        if (c.addressLine != null || c.place.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(top: 4),
            child: Text([if (c.addressLine != null) c.addressLine!, if (c.place.isNotEmpty) c.place].join(', ')),
          ),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Wrap(spacing: 24, runSpacing: 12, children: [
              SellingFact(label: l10n.paymentTermsLabel, value: c.paymentTerms),
              if (c.discountPct > 0)
                SellingFact(label: l10n.discountLabel, value: '${formatQuantity(c.discountPct, locale)} %'),
              if (c.priceList != null) SellingFact(label: l10n.priceListLabel, value: c.priceList!),
              if (c.sdiCode != null) SellingFact(label: l10n.sdiCodeLabel, value: c.sdiCode!),
              if (c.phone != null) SellingFact(label: l10n.phoneLabel, value: c.phone!),
              if (c.email != null) SellingFact(label: l10n.emailLabel, value: c.email!),
              if (c.pec != null) SellingFact(label: l10n.pecLabel, value: c.pec!),
              if (c.contactPerson != null) SellingFact(label: l10n.contactPersonLabel, value: c.contactPerson!),
            ]),
          ),
        ),
        if (c.notes != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(c.notes!)),
        const SizedBox(height: 16),
        Text(l10n.customerOrders, style: theme.textTheme.titleMedium),
        orders.when(
          loading: () => const Padding(padding: EdgeInsets.all(16), child: LinearProgressIndicator()),
          error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(customerOrdersProvider(c.name))),
          data: (rows) => rows.isEmpty
              ? Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(l10n.noSalesOrders))
              : Column(children: [for (final o in rows.take(20)) SalesOrderTile(order: o, showCustomer: false)]),
        ),
        const SizedBox(height: 16),
        Text(l10n.recentDeliveryNotes, style: theme.textTheme.titleMedium),
        notes.when(
          loading: () => const Padding(padding: EdgeInsets.all(16), child: LinearProgressIndicator()),
          error: (error, _) =>
              ErrorView(error: error, onRetry: () => ref.invalidate(customerDeliveryNotesProvider(c.name))),
          data: (rows) => rows.isEmpty
              ? Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(l10n.noDeliveryNotes))
              : Column(children: [for (final n in rows.take(10)) DeliveryNoteTile(note: n, showCustomer: false)]),
        ),
        const SizedBox(height: 12),
        Text(l10n.sellingOnWeb, style: theme.textTheme.bodySmall),
      ],
    );
  }
}
