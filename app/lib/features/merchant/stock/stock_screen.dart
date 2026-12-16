import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/barcode_scanner_screen.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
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

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final items = ref.watch(stockItemsProvider(_query));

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
              ],
            ),
          ),
          Expanded(
            child: items.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (error, _) => ErrorView(
                error: error,
                onRetry: () => ref.invalidate(stockItemsProvider(_query)),
              ),
              data: (rows) {
                if (rows.isEmpty) return Center(child: Text(l10n.noItems));
                return RefreshIndicator(
                  onRefresh: () => ref.refresh(stockItemsProvider(_query).future),
                  child: ListView.separated(
                    padding: const EdgeInsets.only(bottom: 88), // spazio per il pulsante
                    itemCount: rows.length,
                    separatorBuilder: (_, _) => const Divider(height: 1),
                    itemBuilder: (context, index) {
                      final item = rows[index];
                      return ListTile(
                        title: Text(item.name),
                        subtitle: Text(item.code),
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
                                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                                          color: item.isOutOfStock ? scheme.error : null,
                                        ),
                                  ),
                                ],
                              ),
                      );
                    },
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
