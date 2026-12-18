import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/features/merchant/selling/sales_order_screen.dart' show SellingFact;
import 'package:app_negozi/features/merchant/selling/selling_providers.dart';
import 'package:app_negozi/features/merchant/selling/selling_screen.dart';

/// Scheda di un DDT: destinatario, trasporto (colli, peso, vettore) e righe con i lotti
/// usciti. Stampa, resi e fatturazione si fanno dal gestionale web.
class DeliveryNoteScreen extends ConsumerWidget {
  const DeliveryNoteScreen({super.key, required this.name});

  final String name;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final note = ref.watch(deliveryNoteProvider(name));
    return Scaffold(
      appBar: AppBar(title: Text(name)),
      body: note.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(deliveryNoteProvider(name))),
        data: (d) => _Body(note: d),
      ),
      bottomNavigationBar: note.value == null
          ? null
          : SafeArea(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 12),
                child: Text(l10n.deliveryNoteOnWeb, style: Theme.of(context).textTheme.bodySmall),
              ),
            ),
    );
  }
}

class _Body extends StatelessWidget {
  const _Body({required this.note});

  final DeliveryNote note;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final d = note;
    final (status, color) = deliveryNoteStatusLabel(l10n, scheme, d.status);
    final orders = {for (final i in d.items) ?i.salesOrder};
    final transportBy = switch (d.transportBy) {
      'Destinatario' => l10n.transportByRecipient,
      'Vettore' => l10n.transportByCarrier,
      'Mittente' => l10n.transportBySender,
      _ => null,
    };

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      children: [
        Text(d.customerName, style: theme.textTheme.titleLarge),
        Text(
            [
              d.numbered ? l10n.deliveryNoteNumber(d.name) : l10n.deliveryNoteDraft,
              formatDate(d.postingDate, locale),
              if (d.warehouse != null) d.warehouse!,
            ].join(' · '),
            style: theme.textTheme.bodySmall),
        const SizedBox(height: 4),
        Wrap(spacing: 8, runSpacing: 4, children: [
          Chip(label: Text(status), labelStyle: TextStyle(color: color)),
          if (d.isReturn) Chip(label: Text(l10n.returnOf(d.returnAgainst ?? ''))),
          ActionChip(
            avatar: const Icon(Icons.person_outline, size: 18),
            label: Text(l10n.customerLabel),
            onPressed: () => context.push(Routes.customer(d.customer)),
          ),
          for (final o in orders)
            ActionChip(
              avatar: const Icon(Icons.assignment_outlined, size: 18),
              label: Text(o),
              onPressed: () => context.push(Routes.salesOrder(o)),
            ),
        ]),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Wrap(spacing: 24, runSpacing: 12, children: [
              SellingFact(label: l10n.orderTotal, value: formatPrice(d.grandTotal, locale), strong: true),
              if (d.transportReason != null) SellingFact(label: l10n.transportReasonLabel, value: d.transportReason!),
              if (transportBy != null) SellingFact(label: l10n.transportByLabel, value: transportBy),
              if (d.carrier != null) SellingFact(label: l10n.carrierLabel, value: d.carrier!),
              if (d.packages != null) SellingFact(label: l10n.packagesLabel, value: '${d.packages}'),
              if (d.grossWeight != null)
                SellingFact(label: l10n.grossWeightLabel, value: formatQuantity(d.grossWeight!, locale)),
              if (d.goodsAppearance != null) SellingFact(label: l10n.goodsAppearanceLabel, value: d.goodsAppearance!),
            ]),
          ),
        ),
        const SizedBox(height: 16),
        Text(l10n.shippedGoods, style: theme.textTheme.titleMedium),
        for (final i in d.items)
          ListTile(
            key: Key('dn-line-${i.itemCode}'),
            contentPadding: EdgeInsets.zero,
            title: Text(i.itemName),
            subtitle: Text([
              i.itemCode,
              if (i.batches != null) l10n.batchesUsed(i.batches!),
              if (i.serialNo != null) i.serialNo!.replaceAll('\n', ', '),
              if (i.returnedQty > 0) l10n.returnedQty(formatQuantity(i.returnedQty, locale)),
            ].join(' · ')),
            trailing: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Text('${formatQuantity(i.qty, locale)} ${i.uom}', style: theme.textTheme.titleSmall),
                Text(formatPrice(i.amount, locale), style: theme.textTheme.bodySmall),
              ],
            ),
            onTap: () => context.push(Routes.stockItem(i.itemCode)),
          ),
        if (d.remarks != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(d.remarks!)),
        if (d.stockEntry != null)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.stockEntryRef(d.stockEntry!), style: theme.textTheme.bodySmall),
          ),
      ],
    );
  }
}
