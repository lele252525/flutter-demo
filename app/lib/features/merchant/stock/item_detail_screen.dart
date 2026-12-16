import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Scheda di un articolo: giacenza per magazzino, prezzi, codici, ultimi movimenti.
class ItemDetailScreen extends ConsumerWidget {
  const ItemDetailScreen({super.key, required this.code});

  final String code;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final detail = ref.watch(itemDetailProvider(code));

    return Scaffold(
      appBar: AppBar(title: Text(detail.value?.name ?? code)),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => context.push(Routes.receiptFor(code)),
        icon: const Icon(Icons.move_to_inbox_outlined),
        label: Text(l10n.receiveGoods),
      ),
      body: detail.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(itemDetailProvider(code))),
        data: (item) => RefreshIndicator(
          onRefresh: () async {
            ref.invalidate(itemMovementsProvider(code));
            ref.invalidate(itemDetailProvider(code));
            await ref.read(itemDetailProvider(code).future);
          },
          child: _ItemBody(item: item),
        ),
      ),
    );
  }
}

class _ItemBody extends ConsumerWidget {
  const _ItemBody({required this.item});

  final ItemDetail item;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final text = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final movements = ref.watch(itemMovementsProvider(item.code));
    String qty(double q) => '${formatQuantity(q, locale)} ${item.stockUom}';

    return ListView(
      padding: const EdgeInsets.only(bottom: 96),
      children: [
        // Testata: codice e cifre principali
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(item.code, style: text.bodyMedium?.copyWith(color: scheme.onSurfaceVariant)),
              if (item.brand != null) Text(item.brand!, style: text.bodyMedium),
              const SizedBox(height: 16),
              Row(
                children: [
                  _Figure(
                    label: l10n.totalStock,
                    value: item.isStockItem ? qty(item.totalQuantity) : l10n.service,
                    warn: item.isStockItem && item.totalQuantity <= 0,
                  ),
                  _Figure(label: l10n.sellingPrice, value: formatPrice(item.price, locale)),
                  _Figure(label: l10n.stockValue, value: formatPrice(item.totalValue, locale)),
                ],
              ),
            ],
          ),
        ),
        if (item.description case final description? when description.isNotEmpty)
          Padding(padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8), child: Text(description)),

        if (item.isStockItem) ...[
          _Section(l10n.itemStock),
          if (item.stock.isEmpty) ListTile(title: Text(l10n.noStock)),
          for (final s in item.stock)
            ListTile(
              leading: const Icon(Icons.warehouse_outlined),
              title: Text(s.warehouse),
              subtitle: Text('${l10n.unitCost} ${formatPrice(s.unitCost, locale)}'),
              trailing: Text(qty(s.quantity), style: text.titleMedium),
            ),
        ],

        if (item.prices.isNotEmpty) ...[
          _Section(l10n.itemPrices),
          for (final p in item.prices)
            ListTile(
              title: Text(p.priceList),
              subtitle: Text(p.uom),
              trailing: Text(formatPrice(p.price, locale), style: text.titleMedium),
            ),
          ListTile(
            title: Text(l10n.purchaseCost),
            trailing: Text(formatPrice(item.cost, locale), style: text.titleMedium),
          ),
        ],

        if (item.barcodes.isNotEmpty || item.packs.isNotEmpty) ...[
          _Section(l10n.itemBarcodes),
          for (final b in item.barcodes)
            ListTile(
              leading: const Icon(Icons.qr_code_2),
              title: Text(b.code, style: const TextStyle(fontFeatures: [FontFeature.tabularFigures()])),
              trailing: Text(b.uom, style: text.bodyLarge),
            ),
          for (final p in item.packs)
            ListTile(
              leading: const Icon(Icons.inventory_2_outlined),
              title: Text(l10n.packContains(p.uom, formatQuantity(p.factor, locale), item.stockUom)),
            ),
        ],

        _Section(l10n.recentMovements),
        movements.when(
          loading: () => const Padding(
            padding: EdgeInsets.all(16),
            child: Center(child: CircularProgressIndicator()),
          ),
          error: (error, _) => ListTile(title: Text(l10n.genericError)),
          data: (rows) => Column(
            children: [
              if (rows.isEmpty) ListTile(title: Text(l10n.noMovements)),
              for (final m in rows)
                ListTile(
                  leading: Icon(
                    m.isStocktake
                        ? Icons.fact_check_outlined
                        : m.quantity >= 0
                            ? Icons.south_west
                            : Icons.north_east,
                    color: m.isStocktake ? null : (m.quantity >= 0 ? scheme.primary : scheme.error),
                  ),
                  title: Text(
                    m.isStocktake
                        ? l10n.stocktake
                        : '${m.quantity > 0 ? '+' : '−'}${formatQuantity(m.quantity.abs(), locale)} ${item.stockUom}',
                  ),
                  subtitle: Text('${formatDateTime(m.date, locale)} · ${m.warehouse} · ${m.document}'),
                  trailing: Text(l10n.balanceAfter(formatQuantity(m.balance, locale))),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

class _Section extends StatelessWidget {
  const _Section(this.title);

  final String title;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 24, 16, 4),
        child: Text(title, style: Theme.of(context).textTheme.titleMedium),
      );
}

class _Figure extends StatelessWidget {
  const _Figure({required this.label, required this.value, this.warn = false});

  final String label;
  final String value;
  final bool warn;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    return Expanded(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: text.bodySmall?.copyWith(color: scheme.onSurfaceVariant)),
          Text(value, style: text.titleLarge?.copyWith(color: warn ? scheme.error : null)),
        ],
      ),
    );
  }
}
