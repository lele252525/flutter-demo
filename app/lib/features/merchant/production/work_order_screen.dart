import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/manufacturing_repository.dart';
import 'package:app_negozi/features/merchant/production/production_providers.dart';
import 'package:app_negozi/features/merchant/production/production_screen.dart';

/// Scheda di un ordine di produzione: materiali, costi e, se è in bozza, la conferma.
/// Correzioni dei consumi e storno si fanno nel gestionale web.
class WorkOrderScreen extends ConsumerStatefulWidget {
  const WorkOrderScreen({super.key, required this.name});

  final String name;

  @override
  ConsumerState<WorkOrderScreen> createState() => _WorkOrderScreenState();
}

class _WorkOrderScreenState extends ConsumerState<WorkOrderScreen> {
  bool _busy = false;

  Future<void> _confirm() async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.confirmProduction),
        content: Text(l10n.confirmProductionMessage),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(false), child: Text(l10n.cancel)),
          FilledButton(onPressed: () => Navigator.of(context).pop(true), child: Text(l10n.confirmProduction)),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    setState(() => _busy = true);
    try {
      final order = await ref.read(manufacturingRepositoryProvider).confirmWorkOrder(widget.name);
      refreshProduction(ref);
      messenger.showSnackBar(SnackBar(content: Text(l10n.productionRecorded(order.name))));
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final order = ref.watch(workOrderProvider(widget.name));
    return Scaffold(
      appBar: AppBar(title: Text(widget.name)),
      floatingActionButton: order.value?.isDraft ?? false
          ? FloatingActionButton.extended(
              key: const Key('confirm-work-order'),
              onPressed: _busy ? null : _confirm,
              icon: const Icon(Icons.check),
              label: Text(l10n.confirmProduction),
            )
          : null,
      body: order.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(workOrderProvider(widget.name))),
        data: (o) => _WorkOrderBody(order: o),
      ),
    );
  }
}

class _WorkOrderBody extends StatelessWidget {
  const _WorkOrderBody({required this.order});

  final WorkOrder order;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final (status, color) = workOrderStatusLabel(l10n, scheme, order.status);
    final done = order.status == WorkOrderStatus.completed;

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
      children: [
        Text(l10n.productionOf('${formatQuantity(order.qty, locale)} ${order.stockUom}', order.itemName),
            style: theme.textTheme.titleLarge),
        Text('${formatDate(order.postingDate, locale)} · ${order.warehouse}', style: theme.textTheme.bodySmall),
        const SizedBox(height: 4),
        Wrap(spacing: 8, children: [
          Chip(label: Text(status), labelStyle: TextStyle(color: color)),
          ActionChip(
            avatar: const Icon(Icons.account_tree_outlined, size: 18),
            label: Text(order.bom),
            onPressed: () => context.push(Routes.bom(order.bom)),
          ),
        ]),
        if (order.configuration != null) Text(order.configuration!),
        if (order.isDraft)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.draftOrderNote, style: TextStyle(color: scheme.tertiary)),
          ),
        if (order.status == WorkOrderStatus.reversed)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(l10n.reversedNote(order.reversalReason ?? ''), style: TextStyle(color: scheme.error)),
          ),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Wrap(spacing: 24, runSpacing: 12, children: [
              _Fact(label: l10n.standardCostPerPiece, value: formatPrice(order.standardCost, locale)),
              if (done) ...[
                _Fact(label: l10n.actualCostPerPiece, value: formatPrice(order.unitCost, locale), strong: true),
                _Fact(label: l10n.materialsLabel, value: formatPrice(order.materialCost, locale)),
                _Fact(label: l10n.labourLabel, value: formatPrice(order.operatingCost, locale)),
              ],
              if (order.stockEntry != null) _Fact(label: l10n.stockEntryLabel, value: order.stockEntry!),
            ]),
          ),
        ),
        const SizedBox(height: 16),
        Text(order.isDraft ? l10n.materialsReserved : l10n.materialsUsed, style: theme.textTheme.titleMedium),
        for (final i in order.items)
          ListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(i.itemName),
            subtitle: Text(i.itemCode),
            onTap: () => context.push(Routes.stockItem(i.itemCode)),
            trailing: Text(
              '${formatQuantity(i.consumedQty, locale)} ${i.stockUom}',
              style: theme.textTheme.titleMedium?.copyWith(
                color: i.consumedQty != i.requiredQty ? scheme.error : null,
              ),
            ),
          ),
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
      children: [
        Text(label, style: theme.textTheme.bodySmall),
        Text(value, style: strong ? theme.textTheme.headlineSmall : theme.textTheme.titleMedium),
      ],
    );
  }
}
