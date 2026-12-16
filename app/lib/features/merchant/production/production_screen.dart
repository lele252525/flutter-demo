import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/features/merchant/production/production_providers.dart';

/// Produzione: due schede, le distinte base (da cui si produce) e gli ordini di produzione.
class ProductionScreen extends StatelessWidget {
  const ProductionScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(l10n.production),
          bottom: TabBar(tabs: [Tab(text: l10n.bomsTab), Tab(text: l10n.workOrdersTab)]),
        ),
        body: const TabBarView(children: [_BomList(), _WorkOrderList()]),
      ),
    );
  }
}

/// Testo e colore dello stato di una distinta.
(String, Color) bomStatusLabel(AppLocalizations l10n, ColorScheme scheme, BomStatus status) => switch (status) {
      BomStatus.released => (l10n.bomStatusReleased, scheme.primary),
      BomStatus.draft => (l10n.bomStatusDraft, scheme.tertiary),
      BomStatus.obsolete => (l10n.bomStatusObsolete, scheme.outline),
    };

/// Testo e colore dello stato di un ordine.
(String, Color) workOrderStatusLabel(AppLocalizations l10n, ColorScheme scheme, WorkOrderStatus status) =>
    switch (status) {
      WorkOrderStatus.completed => (l10n.woStatusCompleted, scheme.primary),
      WorkOrderStatus.draft => (l10n.woStatusDraft, scheme.tertiary),
      WorkOrderStatus.reversed => (l10n.woStatusReversed, scheme.error),
    };

class _BomList extends ConsumerWidget {
  const _BomList();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final boms = ref.watch(bomsProvider(''));
    return boms.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(bomsProvider(''))),
      data: (rows) => rows.isEmpty
          ? Center(child: Padding(padding: const EdgeInsets.all(24), child: Text(l10n.noBoms, textAlign: TextAlign.center)))
          : RefreshIndicator(
              onRefresh: () => ref.refresh(bomsProvider('').future),
              child: ListView.separated(
                itemCount: rows.length,
                separatorBuilder: (_, _) => const Divider(height: 1),
                itemBuilder: (context, index) {
                  final b = rows[index];
                  final (status, color) = bomStatusLabel(l10n, scheme, b.status);
                  return ListTile(
                    leading: const Icon(Icons.account_tree_outlined),
                    title: Text(b.itemName),
                    subtitle: Text([
                      b.name,
                      l10n.componentCount(b.components),
                      if (b.category != null) b.category!,
                      if (b.configurable) l10n.configurableBadge,
                    ].join(' · ')),
                    trailing: Text(status, style: TextStyle(color: color)),
                    onTap: () => context.push(Routes.bom(b.name)),
                  );
                },
              ),
            ),
    );
  }
}

class _WorkOrderList extends ConsumerWidget {
  const _WorkOrderList();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final orders = ref.watch(workOrdersProvider);
    return orders.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(workOrdersProvider)),
      data: (rows) => rows.isEmpty
          ? Center(child: Text(l10n.noWorkOrders))
          : RefreshIndicator(
              onRefresh: () => ref.refresh(workOrdersProvider.future),
              child: ListView.separated(
                itemCount: rows.length,
                separatorBuilder: (_, _) => const Divider(height: 1),
                itemBuilder: (context, index) {
                  final o = rows[index];
                  final (status, color) = workOrderStatusLabel(l10n, scheme, o.status);
                  return ListTile(
                    leading: const Icon(Icons.precision_manufacturing_outlined),
                    title: Text(l10n.productionOf('${formatQuantity(o.qty, locale)} ${o.stockUom}', o.itemName)),
                    subtitle: Text('${o.name} · ${formatDate(o.postingDate, locale)}'
                        '${o.configuration != null ? ' · ${o.configuration}' : ''}'),
                    trailing: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.end,
                      children: [
                        Text(status, style: TextStyle(color: color)),
                        if (o.status == WorkOrderStatus.completed)
                          Text(formatPrice(o.unitCost, locale), style: Theme.of(context).textTheme.bodySmall),
                      ],
                    ),
                    onTap: () => context.push(Routes.workOrder(o.name)),
                  );
                },
              ),
            ),
    );
  }
}
