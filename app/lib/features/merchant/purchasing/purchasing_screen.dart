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

/// Acquisti: tre schede, gli ordini ai fornitori, cosa ordinare e i fornitori.
/// Fatture, pagamenti e anagrafiche complete sono nel gestionale web.
class PurchasingScreen extends StatelessWidget {
  const PurchasingScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(
          title: Text(l10n.purchasing),
          bottom: TabBar(tabs: [
            Tab(text: l10n.purchaseOrdersTab),
            Tab(text: l10n.toOrderTab),
            Tab(text: l10n.suppliersTab),
          ]),
        ),
        body: const TabBarView(children: [_OrderList(), _ProposalList(), _SupplierList()]),
      ),
    );
  }
}

/// Testo e colore dello stato di un ordine (in ritardo prevale su "da ricevere").
(String, Color) purchaseOrderStatusLabel(
        AppLocalizations l10n, ColorScheme scheme, PurchaseOrderStatus status, {bool late = false}) =>
    late
        ? (l10n.poLate, scheme.error)
        : switch (status) {
            PurchaseOrderStatus.draft => (l10n.poStatusDraft, scheme.tertiary),
            PurchaseOrderStatus.toReceive => (l10n.poStatusToReceive, scheme.primary),
            PurchaseOrderStatus.completed => (l10n.poStatusCompleted, scheme.outline),
            PurchaseOrderStatus.closed => (l10n.poStatusClosed, scheme.outline),
            PurchaseOrderStatus.cancelled => (l10n.poStatusCancelled, scheme.error),
          };

/// Una riga d'ordine negli elenchi (usata anche nella scheda fornitore).
class PurchaseOrderTile extends StatelessWidget {
  const PurchaseOrderTile({super.key, required this.order, this.showSupplier = true});

  final PurchaseOrderSummary order;
  final bool showSupplier;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final o = order;
    final (status, color) = purchaseOrderStatusLabel(l10n, scheme, o.status, late: o.late);
    return ListTile(
      leading: const Icon(Icons.local_shipping_outlined),
      title: Text(showSupplier ? o.supplierName : o.name),
      subtitle: Text([
        if (showSupplier) o.name,
        if (o.scheduleDate != null) l10n.deliveryOn(formatDate(o.scheduleDate!, locale)),
        formatPrice(o.grandTotal, locale),
      ].join(' · ')),
      trailing: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Text(status, style: TextStyle(color: color)),
          if (o.status == PurchaseOrderStatus.toReceive && o.perReceived > 0)
            Text(l10n.receivedPercent(formatQuantity(o.perReceived.roundToDouble(), locale)),
                style: Theme.of(context).textTheme.bodySmall),
        ],
      ),
      onTap: () => context.push(Routes.purchaseOrder(o.name)),
    );
  }
}

class _OrderList extends ConsumerStatefulWidget {
  const _OrderList();

  @override
  ConsumerState<_OrderList> createState() => _OrderListState();
}

class _OrderListState extends ConsumerState<_OrderList> {
  var _filter = PurchaseOrderFilter.open;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final orders = ref.watch(purchaseOrdersProvider(_filter));
    return Column(
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
          child: Row(
            spacing: 8,
            children: [
              for (final (filter, label) in [
                (PurchaseOrderFilter.open, l10n.filterOpenOrders),
                (PurchaseOrderFilter.late, l10n.filterLateOrders),
                (PurchaseOrderFilter.draft, l10n.filterDraftOrders),
                (PurchaseOrderFilter.all, l10n.filterAll),
              ])
                ChoiceChip(
                  label: Text(label),
                  selected: _filter == filter,
                  onSelected: (_) => setState(() => _filter = filter),
                ),
            ],
          ),
        ),
        Expanded(
          child: orders.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(purchaseOrdersProvider(_filter))),
            data: (rows) => rows.isEmpty
                ? Center(child: Text(l10n.noPurchaseOrders))
                : RefreshIndicator(
                    onRefresh: () => ref.refresh(purchaseOrdersProvider(_filter).future),
                    child: ListView.separated(
                      itemCount: rows.length,
                      separatorBuilder: (_, _) => const Divider(height: 1),
                      itemBuilder: (context, index) => PurchaseOrderTile(order: rows[index]),
                    ),
                  ),
          ),
        ),
      ],
    );
  }
}

/// Cosa ordinare: si spuntano gli articoli (quelli con un fornitore lo sono già),
/// si corregge la quantità e si creano gli ordini in bozza, uno per fornitore.
class _ProposalList extends ConsumerStatefulWidget {
  const _ProposalList();

  @override
  ConsumerState<_ProposalList> createState() => _ProposalListState();
}

class _ProposalListState extends ConsumerState<_ProposalList> {
  /// Articoli tolti dalla scelta (di base si ordina tutto ciò che ha un fornitore).
  final _skipped = <String>{};
  final _quantities = <String, double>{};
  bool _busy = false;

  Future<void> _editQuantity(PurchaseProposal p) async {
    final value = await showDialog<double>(
      context: context,
      builder: (_) => _QuantityDialog(proposal: p, initial: _quantities[p.itemCode] ?? p.qty),
    );
    if (value != null && value >= 0) setState(() => _quantities[p.itemCode] = value);
  }

  Future<void> _create(List<PurchaseProposal> chosen) async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final router = GoRouter.of(context);
    setState(() => _busy = true);
    try {
      final created = await ref.read(buyingRepositoryProvider).createOrders(chosen, quantities: _quantities);
      refreshPurchasing(ref);
      messenger.showSnackBar(SnackBar(content: Text(l10n.ordersCreated(created.join(', ')))));
      if (created.length == 1) router.push(Routes.purchaseOrder(created.single));
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final proposals = ref.watch(purchaseProposalsProvider);
    return proposals.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(purchaseProposalsProvider)),
      data: (rows) {
        if (rows.isEmpty) {
          return Center(
              child: Padding(padding: const EdgeInsets.all(24), child: Text(l10n.proposalsEmpty, textAlign: TextAlign.center)));
        }
        final chosen = [
          for (final p in rows)
            if (p.supplier != null && !_skipped.contains(p.itemCode) && (_quantities[p.itemCode] ?? p.qty) > 0) p,
        ];
        return Column(
          children: [
            Expanded(
              child: RefreshIndicator(
                onRefresh: () => ref.refresh(purchaseProposalsProvider.future),
                child: ListView.separated(
                  itemCount: rows.length,
                  separatorBuilder: (_, _) => const Divider(height: 1),
                  itemBuilder: (context, index) {
                    final p = rows[index];
                    final qty = _quantities[p.itemCode] ?? p.qty;
                    final canOrder = p.supplier != null;
                    return ListTile(
                      key: Key('proposal-${p.itemCode}'),
                      leading: Checkbox(
                        value: canOrder && !_skipped.contains(p.itemCode),
                        onChanged: canOrder
                            ? (v) => setState(() => v == true ? _skipped.remove(p.itemCode) : _skipped.add(p.itemCode))
                            : null,
                      ),
                      title: Text(p.itemName),
                      subtitle: Text([
                        canOrder ? p.supplierName! : l10n.noSupplierYet,
                        l10n.stockNowShort('${formatQuantity(p.actualQty, locale)} ${p.stockUom}'),
                        l10n.missingQty('${formatQuantity(p.neededStockQty, locale)} ${p.stockUom}'),
                      ].join(' · '),
                          style: canOrder ? null : TextStyle(color: scheme.error)),
                      trailing: Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        crossAxisAlignment: CrossAxisAlignment.end,
                        children: [
                          Text('${formatQuantity(qty, locale)} ${p.uom}', style: Theme.of(context).textTheme.titleSmall),
                          Text(formatPrice(qty * p.rate, locale), style: Theme.of(context).textTheme.bodySmall),
                        ],
                      ),
                      onTap: canOrder ? () => _editQuantity(p) : null,
                    );
                  },
                ),
              ),
            ),
            SafeArea(
              top: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                child: SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    key: const Key('create-orders'),
                    onPressed: _busy || chosen.isEmpty ? null : () => _create(chosen),
                    icon: const Icon(Icons.add_shopping_cart),
                    label: Text(l10n.createOrdersButton(chosen.length)),
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

/// Quantità da ordinare: il dialogo possiede il suo campo (e lo chiude quando sparisce).
class _QuantityDialog extends StatefulWidget {
  const _QuantityDialog({required this.proposal, required this.initial});

  final PurchaseProposal proposal;
  final double initial;

  @override
  State<_QuantityDialog> createState() => _QuantityDialogState();
}

class _QuantityDialogState extends State<_QuantityDialog> {
  late final _controller = TextEditingController(
      text: widget.initial == widget.initial.roundToDouble() ? widget.initial.toInt().toString() : '${widget.initial}');

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return AlertDialog(
      title: Text(widget.proposal.itemName),
      content: TextField(
        key: const Key('proposal-qty'),
        controller: _controller,
        autofocus: true,
        keyboardType: const TextInputType.numberWithOptions(decimal: true),
        decoration: InputDecoration(labelText: l10n.orderQuantity, suffixText: widget.proposal.uom),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: Text(l10n.cancel)),
        FilledButton(
          onPressed: () => Navigator.of(context).pop(double.tryParse(_controller.text.trim().replaceAll(',', '.'))),
          child: Text(l10n.ok),
        ),
      ],
    );
  }
}

class _SupplierList extends ConsumerStatefulWidget {
  const _SupplierList();

  @override
  ConsumerState<_SupplierList> createState() => _SupplierListState();
}

class _SupplierListState extends ConsumerState<_SupplierList> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final suppliers = ref.watch(suppliersProvider(_query));
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
          child: TextField(
            onChanged: (v) => setState(() => _query = v.trim()),
            textInputAction: TextInputAction.search,
            decoration: InputDecoration(
              hintText: l10n.searchSuppliers,
              prefixIcon: const Icon(Icons.search),
              border: const OutlineInputBorder(),
              isDense: true,
            ),
          ),
        ),
        Expanded(
          child: suppliers.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(suppliersProvider(_query))),
            data: (rows) => rows.isEmpty
                ? Center(
                    child: Padding(
                        padding: const EdgeInsets.all(24), child: Text(l10n.noSuppliers, textAlign: TextAlign.center)))
                : ListView.separated(
                    itemCount: rows.length,
                    separatorBuilder: (_, _) => const Divider(height: 1),
                    itemBuilder: (context, index) {
                      final s = rows[index];
                      return ListTile(
                        leading: const Icon(Icons.storefront_outlined),
                        title: Text(s.supplierName),
                        subtitle: Text([s.name, if (s.city != null) s.city!, if (s.phone != null) s.phone!].join(' · ')),
                        trailing: s.openOrders > 0 ? Text(l10n.openOrdersCount(s.openOrders)) : null,
                        onTap: () => context.push(Routes.supplier(s.name)),
                      );
                    },
                  ),
          ),
        ),
      ],
    );
  }
}
