import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/buying_repository.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_providers.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_screen.dart';

/// Scheda di un ordine al fornitore: righe con quanto è arrivato e, a seconda dello
/// stato, la conferma della bozza o il ricevimento della merce.
class PurchaseOrderScreen extends ConsumerStatefulWidget {
  const PurchaseOrderScreen({super.key, required this.name});

  final String name;

  @override
  ConsumerState<PurchaseOrderScreen> createState() => _PurchaseOrderScreenState();
}

class _PurchaseOrderScreenState extends ConsumerState<PurchaseOrderScreen> {
  bool _busy = false;

  Future<void> _confirm() async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.confirmPurchaseOrder),
        content: Text(l10n.confirmPurchaseOrderMessage),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(false), child: Text(l10n.cancel)),
          FilledButton(onPressed: () => Navigator.of(context).pop(true), child: Text(l10n.confirmPurchaseOrder)),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    setState(() => _busy = true);
    try {
      final order = await ref.read(buyingRepositoryProvider).confirmPurchaseOrder(widget.name);
      refreshPurchasing(ref);
      messenger.showSnackBar(SnackBar(content: Text(l10n.purchaseOrderConfirmed(order.name))));
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final order = ref.watch(purchaseOrderProvider(widget.name));
    final o = order.value;
    return Scaffold(
      appBar: AppBar(title: Text(widget.name)),
      floatingActionButton: switch (o?.status) {
        PurchaseOrderStatus.draft => FloatingActionButton.extended(
            key: const Key('confirm-purchase-order'),
            onPressed: _busy ? null : _confirm,
            icon: const Icon(Icons.check),
            label: Text(l10n.confirmPurchaseOrder),
          ),
        PurchaseOrderStatus.toReceive => FloatingActionButton.extended(
            key: const Key('receive-goods'),
            onPressed: () => context.push(Routes.receiveOrder(widget.name)),
            icon: const Icon(Icons.move_to_inbox_outlined),
            label: Text(l10n.receiveGoodsFromOrder),
          ),
        _ => null,
      },
      body: order.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(purchaseOrderProvider(widget.name))),
        data: (o) => _OrderBody(order: o),
      ),
    );
  }
}

class _OrderBody extends StatelessWidget {
  const _OrderBody({required this.order});

  final PurchaseOrder order;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final late = order.isLateOn(DateTime.now());
    final (status, color) = purchaseOrderStatusLabel(l10n, scheme, order.status, late: late);

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
      children: [
        Text(order.supplierName, style: theme.textTheme.titleLarge),
        Text('${formatDate(order.transactionDate, locale)}${order.warehouse != null ? ' · ${order.warehouse}' : ''}',
            style: theme.textTheme.bodySmall),
        const SizedBox(height: 4),
        Wrap(spacing: 8, children: [
          Chip(label: Text(status), labelStyle: TextStyle(color: color)),
          ActionChip(
            avatar: const Icon(Icons.storefront_outlined, size: 18),
            label: Text(l10n.supplierLabel),
            onPressed: () => context.push(Routes.supplier(order.supplier)),
          ),
        ]),
        if (order.status == PurchaseOrderStatus.draft)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.draftPurchaseOrderNote, style: TextStyle(color: scheme.tertiary)),
          ),
        if (late)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.lateOrderNote, style: TextStyle(color: scheme.error)),
          ),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Wrap(spacing: 24, runSpacing: 12, children: [
              _Fact(label: l10n.orderTotal, value: formatPrice(order.grandTotal, locale), strong: true),
              _Fact(label: l10n.netTotalLabel, value: formatPrice(order.netTotal, locale)),
              if (order.scheduleDate != null)
                _Fact(label: l10n.scheduleDateLabel, value: formatDate(order.scheduleDate!, locale)),
              if (order.status != PurchaseOrderStatus.draft)
                _Fact(
                    label: l10n.receivedLabel,
                    value: '${formatQuantity(order.perReceived.roundToDouble(), locale)} %'),
              if (order.supplierReference != null) _Fact(label: l10n.supplierReference, value: order.supplierReference!),
            ]),
          ),
        ),
        const SizedBox(height: 16),
        Text(l10n.orderLines, style: theme.textTheme.titleMedium),
        for (final i in order.items)
          ListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(i.itemName),
            subtitle: Text([
              i.itemCode,
              if (i.supplierPartNo != null) l10n.supplierCode(i.supplierPartNo!),
              '${formatPrice(i.netRate, locale)} / ${i.uom}',
            ].join(' · ')),
            trailing: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Text('${formatQuantity(i.qty, locale)} ${i.uom}', style: theme.textTheme.titleSmall),
                if (i.uom != i.stockUom)
                  Text('= ${formatQuantity(i.stockQty, locale)} ${i.stockUom}', style: theme.textTheme.bodySmall),
                if (order.status != PurchaseOrderStatus.draft)
                  Text(
                    l10n.receivedOf(formatQuantity(i.receivedQty, locale), formatQuantity(i.qty, locale)),
                    style: theme.textTheme.bodySmall
                        ?.copyWith(color: i.pendingQty <= 0 ? scheme.primary : null),
                  ),
              ],
            ),
            onTap: () => context.push(Routes.stockItem(i.itemCode)),
          ),
        if (order.remarks != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(order.remarks!)),
      ],
    );
  }
}

class _Fact extends StatelessWidget {
  const _Fact({required this.label, required this.value, this.strong = false});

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
