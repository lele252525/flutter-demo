import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/features/merchant/selling/selling_providers.dart';

/// Vendite: tre schede, gli ordini dei clienti, i DDT e i clienti.
/// Offerte, fatture, incassi e anagrafiche complete sono nel gestionale web.
class SellingScreen extends StatelessWidget {
  const SellingScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(
          title: Text(l10n.selling),
          bottom: TabBar(tabs: [
            Tab(text: l10n.salesOrdersTab),
            Tab(text: l10n.deliveryNotesTab),
            Tab(text: l10n.customersTab),
          ]),
        ),
        body: const TabBarView(children: [_OrderList(), _DeliveryNoteList(), _CustomerList()]),
      ),
    );
  }
}

/// Testo e colore dello stato di un ordine del cliente (in ritardo prevale).
(String, Color) salesOrderStatusLabel(AppLocalizations l10n, ColorScheme scheme, SalesOrderStatus status,
        {bool late = false}) =>
    late
        ? (l10n.poLate, scheme.error)
        : switch (status) {
            SalesOrderStatus.draft => (l10n.soStatusDraft, scheme.tertiary),
            SalesOrderStatus.toDeliverAndBill => (l10n.soStatusToDeliver, scheme.primary),
            SalesOrderStatus.toDeliver => (l10n.soStatusToDeliverBilled, scheme.primary),
            SalesOrderStatus.toBill => (l10n.soStatusToBill, scheme.secondary),
            SalesOrderStatus.completed => (l10n.soStatusCompleted, scheme.outline),
            SalesOrderStatus.closed => (l10n.soStatusClosed, scheme.outline),
            SalesOrderStatus.cancelled => (l10n.soStatusCancelled, scheme.error),
          };

/// Testo e colore dello stato di un DDT.
(String, Color) deliveryNoteStatusLabel(AppLocalizations l10n, ColorScheme scheme, DeliveryNoteStatus status) =>
    switch (status) {
      DeliveryNoteStatus.draft => (l10n.dnStatusDraft, scheme.tertiary),
      DeliveryNoteStatus.toBill => (l10n.dnStatusToBill, scheme.primary),
      DeliveryNoteStatus.completed => (l10n.dnStatusCompleted, scheme.outline),
      DeliveryNoteStatus.cancelled => (l10n.dnStatusCancelled, scheme.error),
    };

/// Una riga d'ordine del cliente negli elenchi (usata anche nella scheda cliente).
class SalesOrderTile extends StatelessWidget {
  const SalesOrderTile({super.key, required this.order, this.showCustomer = true});

  final SalesOrderSummary order;
  final bool showCustomer;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final o = order;
    final (status, color) = salesOrderStatusLabel(l10n, scheme, o.status, late: o.late);
    return ListTile(
      key: Key('sales-order-${o.name}'),
      leading: const Icon(Icons.assignment_outlined),
      title: Text(showCustomer ? o.customerName : o.name),
      subtitle: Text([
        if (showCustomer) o.name,
        if (o.deliveryDate != null) l10n.deliveryOn(formatDate(o.deliveryDate!, locale)),
        formatPrice(o.grandTotal, locale),
      ].join(' · ')),
      trailing: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Text(status, style: TextStyle(color: color)),
          if (o.status.toShip && o.perDelivered > 0)
            Text(l10n.deliveredPercent(formatQuantity(o.perDelivered.roundToDouble(), locale)),
                style: Theme.of(context).textTheme.bodySmall),
        ],
      ),
      onTap: () => context.push(Routes.salesOrder(o.name)),
    );
  }
}

/// Un DDT negli elenchi.
class DeliveryNoteTile extends StatelessWidget {
  const DeliveryNoteTile({super.key, required this.note, this.showCustomer = true});

  final DeliveryNoteSummary note;
  final bool showCustomer;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final n = note;
    final (status, color) = deliveryNoteStatusLabel(l10n, scheme, n.status);
    return ListTile(
      key: Key('delivery-note-${n.name}'),
      leading: Icon(n.isReturn ? Icons.assignment_return_outlined : Icons.local_shipping_outlined),
      title: Text(showCustomer ? n.customerName : n.name),
      subtitle: Text([
        if (showCustomer) n.name,
        formatDate(n.postingDate, locale),
        if (n.isReturn) l10n.returnBadge else if (n.transportReason != null && n.transportReason != 'Vendita') n.transportReason!,
        if (n.packages != null) l10n.packagesCount(n.packages!),
      ].join(' · ')),
      trailing: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Text(status, style: TextStyle(color: color)),
          Text(formatPrice(n.grandTotal, locale), style: Theme.of(context).textTheme.bodySmall),
        ],
      ),
      onTap: () => context.push(Routes.deliveryNote(n.name)),
    );
  }
}

/// Una fila di filtri a pillola, scorrevole in orizzontale.
class _Filters<T> extends StatelessWidget {
  const _Filters({required this.options, required this.selected, required this.onSelected});

  final List<(T, String)> options;
  final T selected;
  final ValueChanged<T> onSelected;

  @override
  Widget build(BuildContext context) => SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
        child: Row(
          spacing: 8,
          children: [
            for (final (value, label) in options)
              ChoiceChip(label: Text(label), selected: selected == value, onSelected: (_) => onSelected(value)),
          ],
        ),
      );
}

class _OrderList extends ConsumerStatefulWidget {
  const _OrderList();

  @override
  ConsumerState<_OrderList> createState() => _OrderListState();
}

class _OrderListState extends ConsumerState<_OrderList> {
  var _filter = SalesOrderFilter.toDeliver;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final orders = ref.watch(salesOrdersProvider(_filter));
    return Column(
      children: [
        _Filters(
          options: [
            (SalesOrderFilter.toDeliver, l10n.filterToDeliver),
            (SalesOrderFilter.late, l10n.filterLateOrders),
            (SalesOrderFilter.draft, l10n.filterDraftOrders),
            (SalesOrderFilter.all, l10n.filterAll),
          ],
          selected: _filter,
          onSelected: (f) => setState(() => _filter = f),
        ),
        Expanded(
          child: orders.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(salesOrdersProvider(_filter))),
            data: (rows) => rows.isEmpty
                ? Center(
                    child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Text(l10n.noSalesOrders, textAlign: TextAlign.center)))
                : RefreshIndicator(
                    onRefresh: () => ref.refresh(salesOrdersProvider(_filter).future),
                    child: ListView.separated(
                      itemCount: rows.length,
                      separatorBuilder: (_, _) => const Divider(height: 1),
                      itemBuilder: (context, index) => SalesOrderTile(order: rows[index]),
                    ),
                  ),
          ),
        ),
      ],
    );
  }
}

class _DeliveryNoteList extends ConsumerStatefulWidget {
  const _DeliveryNoteList();

  @override
  ConsumerState<_DeliveryNoteList> createState() => _DeliveryNoteListState();
}

class _DeliveryNoteListState extends ConsumerState<_DeliveryNoteList> {
  var _filter = DeliveryNoteFilter.all;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final notes = ref.watch(deliveryNotesProvider(_filter));
    return Column(
      children: [
        _Filters(
          options: [
            (DeliveryNoteFilter.all, l10n.filterAll),
            (DeliveryNoteFilter.toBill, l10n.dnStatusToBill),
            (DeliveryNoteFilter.draft, l10n.filterDraftOrders),
            (DeliveryNoteFilter.returns, l10n.dnFilterReturns),
          ],
          selected: _filter,
          onSelected: (f) => setState(() => _filter = f),
        ),
        Expanded(
          child: notes.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(deliveryNotesProvider(_filter))),
            data: (rows) => rows.isEmpty
                ? Center(child: Text(l10n.noDeliveryNotes))
                : RefreshIndicator(
                    onRefresh: () => ref.refresh(deliveryNotesProvider(_filter).future),
                    child: ListView.separated(
                      itemCount: rows.length,
                      separatorBuilder: (_, _) => const Divider(height: 1),
                      itemBuilder: (context, index) => DeliveryNoteTile(note: rows[index]),
                    ),
                  ),
          ),
        ),
      ],
    );
  }
}

class _CustomerList extends ConsumerStatefulWidget {
  const _CustomerList();

  @override
  ConsumerState<_CustomerList> createState() => _CustomerListState();
}

class _CustomerListState extends ConsumerState<_CustomerList> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final customers = ref.watch(customersProvider(_query));
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
          child: TextField(
            key: const Key('search-customers'),
            onChanged: (v) => setState(() => _query = v.trim()),
            textInputAction: TextInputAction.search,
            decoration: InputDecoration(
              hintText: l10n.searchCustomers,
              prefixIcon: const Icon(Icons.search),
              border: const OutlineInputBorder(),
              isDense: true,
            ),
          ),
        ),
        Expanded(
          child: customers.when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(customersProvider(_query))),
            data: (rows) => rows.isEmpty
                ? Center(
                    child: Padding(
                        padding: const EdgeInsets.all(24), child: Text(l10n.noCustomers, textAlign: TextAlign.center)))
                : ListView.separated(
                    itemCount: rows.length,
                    separatorBuilder: (_, _) => const Divider(height: 1),
                    itemBuilder: (context, index) {
                      final c = rows[index];
                      return ListTile(
                        key: Key('customer-${c.name}'),
                        leading: const Icon(Icons.person_outline),
                        title: Text(c.customerName),
                        subtitle: Text([c.name, if (c.city != null) c.city!, if (c.phone != null) c.phone!].join(' · ')),
                        trailing: c.openOrders > 0 ? Text(l10n.toDeliverCount(c.openOrders)) : null,
                        onTap: () => context.push(Routes.customer(c.name)),
                      );
                    },
                  ),
          ),
        ),
      ],
    );
  }
}
