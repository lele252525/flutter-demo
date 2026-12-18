import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/selling_repository.dart';
import 'package:app_negozi/features/merchant/selling/selling_providers.dart';
import 'package:app_negozi/features/merchant/selling/selling_screen.dart';

/// Scheda di un ordine del cliente: righe con quanto è già stato consegnato e la
/// giacenza; a seconda dello stato, la conferma della bozza o la spedizione.
class SalesOrderScreen extends ConsumerStatefulWidget {
  const SalesOrderScreen({super.key, required this.name});

  final String name;

  @override
  ConsumerState<SalesOrderScreen> createState() => _SalesOrderScreenState();
}

class _SalesOrderScreenState extends ConsumerState<SalesOrderScreen> {
  bool _busy = false;

  Future<void> _confirm() async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.confirmSalesOrder),
        content: Text(l10n.confirmSalesOrderMessage),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(false), child: Text(l10n.cancel)),
          FilledButton(onPressed: () => Navigator.of(context).pop(true), child: Text(l10n.confirmSalesOrder)),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    setState(() => _busy = true);
    try {
      final order = await ref.read(sellingRepositoryProvider).confirmSalesOrder(widget.name);
      refreshSelling(ref);
      messenger.showSnackBar(SnackBar(content: Text(l10n.salesOrderConfirmed(order.name))));
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final order = ref.watch(salesOrderProvider(widget.name));
    final o = order.value;
    return Scaffold(
      appBar: AppBar(title: Text(widget.name)),
      floatingActionButton: switch (o) {
        SalesOrder(status: SalesOrderStatus.draft) => FloatingActionButton.extended(
            key: const Key('confirm-sales-order'),
            onPressed: _busy ? null : _confirm,
            icon: const Icon(Icons.check),
            label: Text(l10n.confirmSalesOrder),
          ),
        final SalesOrder so when so.status.toShip && so.pendingLines.isNotEmpty => FloatingActionButton.extended(
            key: const Key('ship-goods'),
            onPressed: () => context.push(Routes.shipOrder(widget.name)),
            icon: const Icon(Icons.local_shipping_outlined),
            label: Text(l10n.shipGoods),
          ),
        _ => null,
      },
      body: order.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(salesOrderProvider(widget.name))),
        data: (o) => _OrderBody(order: o),
      ),
    );
  }
}

class _OrderBody extends StatelessWidget {
  const _OrderBody({required this.order});

  final SalesOrder order;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final late = order.isLateOn(DateTime.now());
    final (status, color) = salesOrderStatusLabel(l10n, scheme, order.status, late: late);
    final draft = order.status == SalesOrderStatus.draft;

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
      children: [
        Text(order.customerName, style: theme.textTheme.titleLarge),
        Text('${formatDate(order.transactionDate, locale)}${order.warehouse != null ? ' · ${order.warehouse}' : ''}',
            style: theme.textTheme.bodySmall),
        const SizedBox(height: 4),
        Wrap(spacing: 8, children: [
          Chip(label: Text(status), labelStyle: TextStyle(color: color)),
          ActionChip(
            avatar: const Icon(Icons.person_outline, size: 18),
            label: Text(l10n.customerLabel),
            onPressed: () => context.push(Routes.customer(order.customer)),
          ),
        ]),
        if (draft)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.draftSalesOrderNote, style: TextStyle(color: scheme.tertiary)),
          ),
        if (late)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.lateSalesOrderNote, style: TextStyle(color: scheme.error)),
          ),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Wrap(spacing: 24, runSpacing: 12, children: [
              SellingFact(label: l10n.orderTotal, value: formatPrice(order.grandTotal, locale), strong: true),
              SellingFact(label: l10n.netTotalLabel, value: formatPrice(order.netTotal, locale)),
              if (order.deliveryDate != null)
                SellingFact(label: l10n.requestedDelivery, value: formatDate(order.deliveryDate!, locale)),
              if (!draft)
                SellingFact(
                    label: l10n.deliveredLabel, value: '${formatQuantity(order.perDelivered.roundToDouble(), locale)} %'),
              if (order.customerPo != null) SellingFact(label: l10n.customerReference, value: order.customerPo!),
            ]),
          ),
        ),
        const SizedBox(height: 16),
        Text(l10n.orderLines, style: theme.textTheme.titleMedium),
        for (final i in order.items)
          ListTile(
            key: Key('so-line-${i.itemCode}'),
            contentPadding: EdgeInsets.zero,
            title: Text(i.itemName),
            subtitle: Text([
              i.itemCode,
              '${formatPrice(i.netRate, locale)} / ${i.uom}',
              if (i.pendingQty > 0) l10n.stockNowShort('${formatQuantity(i.actualQty, locale)} ${i.stockUom}'),
            ].join(' · '),
                style: i.pendingQty > 0 && i.shortage && !draft ? TextStyle(color: scheme.error) : null),
            trailing: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Text('${formatQuantity(i.qty, locale)} ${i.uom}', style: theme.textTheme.titleSmall),
                if (!draft)
                  Text(
                    l10n.deliveredOf(formatQuantity(i.deliveredQty, locale), formatQuantity(i.qty, locale)),
                    style: theme.textTheme.bodySmall?.copyWith(color: i.pendingQty <= 0 ? scheme.primary : null),
                  ),
              ],
            ),
            onTap: () => context.push(Routes.stockItem(i.itemCode)),
          ),
        if (order.remarks != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(order.remarks!)),
        const SizedBox(height: 12),
        Text(l10n.sellingOnWeb, style: theme.textTheme.bodySmall),
      ],
    );
  }
}

/// Etichetta piccola e valore, per i riquadri di ordini, DDT e clienti.
class SellingFact extends StatelessWidget {
  const SellingFact({super.key, required this.label, required this.value, this.strong = false});

  final String label;
  final String value;
  final bool strong;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(label, style: theme.textTheme.bodySmall),
        Text(value, style: strong ? theme.textTheme.titleMedium : theme.textTheme.bodyLarge),
      ],
    );
  }
}
