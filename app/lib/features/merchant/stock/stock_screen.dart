import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/barcode_scanner_screen.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Scheda "Magazzino": cosa c'è e quanto, con ricerca e lettura del codice a barre.
class StockScreen extends ConsumerStatefulWidget {
  const StockScreen({super.key});

  @override
  ConsumerState<StockScreen> createState() => _StockScreenState();
}

class _StockScreenState extends ConsumerState<StockScreen> {
  final _search = TextEditingController();
  Timer? _debounce;
  String _query = '';
  StockFilter _filter = StockFilter.all;

  @override
  void dispose() {
    _debounce?.cancel();
    _search.dispose();
    super.dispose();
  }

  /// Si cerca 350 ms dopo l'ultima lettera, non a ogni tasto.
  void _onChanged(String value) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 350), () => setState(() => _query = value.trim()));
  }

  Future<void> _scan() async {
    final l10n = AppLocalizations.of(context);
    final code = await Navigator.of(context).push<String>(
      MaterialPageRoute(builder: (_) => const BarcodeScannerScreen(), fullscreenDialog: true),
    );
    if (code == null || !mounted) return;
    final item = await ref.read(stockRepositoryProvider).itemByBarcode(code);
    if (!mounted) return;
    if (item == null) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(l10n.barcodeNotFound(code))));
    } else {
      context.push(Routes.stockItem(item.code));
    }
  }

  Widget _itemList(BuildContext context, AppLocalizations l10n, Locale locale, ColorScheme scheme) {
    final args = (query: _query, filter: _filter);
    final items = ref.watch(filteredItemsProvider(args));
    return items.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(filteredItemsProvider(args))),
      data: (rows) {
        if (rows.isEmpty) {
          return Center(child: Text(_filter == StockFilter.belowReorder ? l10n.noBelowReorder : l10n.noItems));
        }
        return RefreshIndicator(
          onRefresh: () => ref.refresh(filteredItemsProvider(args).future),
          child: ListView.separated(
            padding: const EdgeInsets.only(bottom: 88), // spazio per il pulsante
            itemCount: rows.length,
            separatorBuilder: (_, _) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final item = rows[index];
              final small = Theme.of(context).textTheme.bodySmall;
              return ListTile(
                title: Text(item.name),
                subtitle: Text.rich(TextSpan(children: [
                  TextSpan(text: item.code),
                  if (item.isTemplate) TextSpan(text: ' · ${l10n.templateBadge} · ${l10n.variantCount(item.variantCount)}'),
                  if (item.hasBatch) TextSpan(text: ' · ${l10n.batchBadge}'),
                  if (item.hasSerial) TextSpan(text: ' · ${l10n.serialBadge}'),
                  if (item.belowReorder)
                    TextSpan(text: ' · ${l10n.belowReorder}', style: TextStyle(color: scheme.error)),
                  if (item.nextExpiry case final expiry?)
                    TextSpan(text: ' · ${l10n.expiresOn(formatDate(expiry, locale))}'),
                ])),
                onTap: () => context.push(Routes.stockItem(item.code)),
                trailing: !item.isStockItem
                    ? Text(l10n.service)
                    : Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        crossAxisAlignment: CrossAxisAlignment.end,
                        children: [
                          Text(
                            '${formatQuantity(item.quantity, locale)} ${item.stockUom}',
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(
                                  color: item.isOutOfStock ? scheme.error : null,
                                ),
                          ),
                          Text(
                            item.isOutOfStock ? l10n.outOfStock : formatPrice(item.price, locale),
                            style: small?.copyWith(color: item.isOutOfStock ? scheme.error : null),
                          ),
                        ],
                      ),
              );
            },
          ),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;

    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => context.push(Routes.manageReceipt),
        icon: const Icon(Icons.move_to_inbox_outlined),
        label: Text(l10n.receiveGoods),
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 8, 4),
            child: Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _search,
                    onChanged: _onChanged,
                    textInputAction: TextInputAction.search,
                    decoration: InputDecoration(
                      hintText: l10n.stockSearchHint,
                      prefixIcon: const Icon(Icons.search),
                      border: const OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                ),
                IconButton(
                  tooltip: l10n.scanBarcode,
                  icon: const Icon(Icons.qr_code_scanner),
                  onPressed: _scan,
                ),
                IconButton(
                  key: const Key('open-selling'),
                  tooltip: l10n.selling,
                  icon: const Icon(Icons.point_of_sale_outlined),
                  onPressed: () => context.push(Routes.manageSelling),
                ),
                IconButton(
                  key: const Key('open-purchasing'),
                  tooltip: l10n.purchasing,
                  icon: const Icon(Icons.local_shipping_outlined),
                  onPressed: () => context.push(Routes.managePurchasing),
                ),
                IconButton(
                  key: const Key('open-production'),
                  tooltip: l10n.production,
                  icon: const Icon(Icons.precision_manufacturing_outlined),
                  onPressed: () => context.push(Routes.manageProduction),
                ),
              ],
            ),
          ),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
            child: Row(
              spacing: 8,
              children: [
                for (final (filter, label) in [
                  (StockFilter.all, l10n.filterAll),
                  (StockFilter.belowReorder, l10n.filterBelowReorder),
                  (StockFilter.expiring, l10n.filterExpiring),
                  (StockFilter.templates, l10n.filterTemplates),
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
            child: _filter == StockFilter.expiring ? const _ExpiringBatches() : _itemList(context, l10n, locale, scheme),
          ),
        ],
      ),
    );
  }
}

/// I lotti che scadono presto (e quelli già scaduti), il primo che scade in cima.
class _ExpiringBatches extends ConsumerWidget {
  const _ExpiringBatches();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final batches = ref.watch(expiringBatchesProvider);
    return batches.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(expiringBatchesProvider)),
      data: (rows) => rows.isEmpty
          ? Center(child: Text(l10n.noExpiringBatches))
          : RefreshIndicator(
              onRefresh: () => ref.refresh(expiringBatchesProvider.future),
              child: ListView.separated(
                padding: const EdgeInsets.only(bottom: 88),
                itemCount: rows.length,
                separatorBuilder: (_, _) => const Divider(height: 1),
                itemBuilder: (context, index) {
                  final b = rows[index];
                  final color = b.expired ? scheme.error : scheme.tertiary;
                  return ListTile(
                    leading: Icon(b.expired ? Icons.event_busy : Icons.event, color: color),
                    title: Text(b.itemName),
                    subtitle: Text('${l10n.batchLabel} ${b.batchNo} · ${b.warehouse}'),
                    onTap: () => context.push(Routes.stockItem(b.itemCode)),
                    trailing: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.end,
                      children: [
                        Text('${formatQuantity(b.quantity, locale)} ${b.stockUom}',
                            style: Theme.of(context).textTheme.titleMedium),
                        Text(expiryText(l10n, b.daysToExpiry),
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: color)),
                      ],
                    ),
                  );
                },
              ),
            ),
    );
  }
}

/// "fra 12 giorni", "scade oggi", "scaduto da 3 giorni".
String expiryText(AppLocalizations l10n, int? days) {
  if (days == null) return l10n.noExpiry;
  return days < 0 ? l10n.expiredAgo(-days) : l10n.expiresIn(days);
}
