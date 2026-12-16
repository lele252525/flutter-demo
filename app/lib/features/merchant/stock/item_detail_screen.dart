import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/features/merchant/production/production_providers.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';
import 'package:app_negozi/features/merchant/stock/stock_screen.dart' show expiryText;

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
              // come si gestisce: modello, variante, lotti, seriali
              if (item.isTemplate || item.variantOf != null || item.hasBatch || item.hasSerial)
                Padding(
                  padding: const EdgeInsets.only(top: 8),
                  child: Wrap(
                    spacing: 8,
                    runSpacing: 4,
                    children: [
                      if (item.isTemplate)
                        Chip(label: Text('${l10n.templateBadge} · ${l10n.variantCount(item.variants.length)}')),
                      if (item.variantOf case final template?)
                        ActionChip(
                          avatar: const Icon(Icons.account_tree_outlined, size: 18),
                          label: Text(l10n.variantOf(item.templateName ?? template)),
                          onPressed: () => context.push(Routes.stockItem(template)),
                        ),
                      for (final a in item.attributes)
                        if (a.value != null) Chip(label: Text('${a.attribute}: ${a.value}')),
                      if (item.hasBatch) Chip(label: Text(item.hasExpiry ? '${l10n.batchTracked} · ${l10n.withExpiry}' : l10n.batchTracked)),
                      if (item.hasSerial) Chip(label: Text(l10n.serialTracked)),
                    ],
                  ),
                ),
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

        // distinta base: c'è solo per i prodotti che si fabbricano (mai per un modello)
        if (!item.isTemplate)
          if (ref.watch(bomsOfItemProvider(item.code)).value case final boms? when boms.isNotEmpty) ...[
            _Section(l10n.itemBom),
            for (final b in boms)
              ListTile(
                leading: const Icon(Icons.account_tree_outlined),
                title: Text('${b.name} · ${l10n.bomVersion(b.version)}'),
                subtitle: Text(l10n.componentCount(b.components)),
                trailing: Text(switch (b.status) {
                  BomStatus.released => l10n.bomStatusReleased,
                  BomStatus.draft => l10n.bomStatusDraft,
                  BomStatus.obsolete => l10n.bomStatusObsolete,
                }),
                onTap: () => context.push(Routes.bom(b.name)),
              ),
          ],

        if (item.isStockItem && !item.isTemplate) ...[
          _Section(l10n.itemStock),
          if (item.stock.isEmpty) ListTile(title: Text(l10n.noStock)),
          for (final s in item.stock)
            ListTile(
              leading: Icon(Icons.warehouse_outlined, color: s.belowReorder ? scheme.error : null),
              title: Text(s.warehouse),
              subtitle: Text([
                '${l10n.unitCost} ${formatPrice(s.unitCost, locale)}',
                if (s.projectedQuantity != s.quantity) l10n.projectedStock(qty(s.projectedQuantity)),
                if (s.reorderLevel case final level?) l10n.reorderBelow(qty(level)),
              ].join(' · ')),
              trailing: Text(qty(s.quantity),
                  style: text.titleMedium?.copyWith(color: s.belowReorder ? scheme.error : null)),
            ),
        ],

        if (item.hasBatch) ...[
          _Section(l10n.itemBatches),
          if (item.batches.isEmpty) ListTile(title: Text(l10n.noBatches)),
          for (final b in item.batches)
            ListTile(
              leading: Icon(b.expired ? Icons.event_busy : Icons.event_available,
                  color: b.expired ? scheme.error : null),
              title: Text('${l10n.batchLabel} ${b.batchNo}'),
              subtitle: Text([
                b.warehouse,
                if (b.expiryDate case final expiry?) l10n.expiresOn(formatDate(expiry, locale)),
              ].join(' · ')),
              trailing: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Text(qty(b.quantity), style: text.titleMedium),
                  if (b.expiryDate != null)
                    Text(expiryText(l10n, b.daysToExpiry),
                        style: text.bodySmall?.copyWith(color: b.expired ? scheme.error : null)),
                ],
              ),
            ),
        ],

        if (item.hasSerial) ...[
          _Section(l10n.itemSerials(item.serialNos.length)),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Wrap(
              spacing: 8,
              runSpacing: 4,
              children: [
                for (final s in item.serialNos)
                  Chip(label: Text(s.serial, style: const TextStyle(fontFeatures: [FontFeature.tabularFigures()]))),
              ],
            ),
          ),
        ],

        if (item.isTemplate) ...[
          _Section(l10n.itemVariants),
          if (item.variants.isEmpty) ListTile(title: Text(l10n.noVariants)),
          for (final v in item.variants)
            ListTile(
              title: Text(v.name),
              subtitle: Text(v.belowReorder ? '${v.code} · ${l10n.belowReorder}' : v.code),
              trailing: Text(qty(v.quantity),
                  style: text.titleMedium?.copyWith(color: v.quantity <= 0 ? scheme.error : null)),
              onTap: () => context.push(Routes.stockItem(v.code)),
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
