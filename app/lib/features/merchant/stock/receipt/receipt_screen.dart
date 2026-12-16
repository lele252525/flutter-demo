import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/barcode_scanner_screen.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/features/merchant/stock/receipt/receipt_view_model.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Carico merce: si leggono i codici a barre (o si cercano gli articoli),
/// si controllano quantità e costi e si conferma. La giacenza cambia subito.
class ReceiptScreen extends ConsumerStatefulWidget {
  const ReceiptScreen({super.key, this.initialItem});

  /// Articolo da cui si parte (carico aperto dalla scheda articolo).
  final String? initialItem;

  @override
  ConsumerState<ReceiptScreen> createState() => _ReceiptScreenState();
}

class _ReceiptScreenState extends ConsumerState<ReceiptScreen> {
  final _notes = TextEditingController();

  ReceiptViewModel get _viewModel => ref.read(receiptViewModelProvider.notifier);

  @override
  void initState() {
    super.initState();
    final initial = widget.initialItem;
    if (initial != null) {
      // dopo il primo disegno: il provider non si modifica durante il build
      WidgetsBinding.instance.addPostFrameCallback((_) => _viewModel.addItemCode(initial));
    }
  }

  @override
  void dispose() {
    _notes.dispose();
    super.dispose();
  }

  Future<void> _scan() async {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    await Navigator.of(context).push<void>(MaterialPageRoute(
      fullscreenDialog: true,
      builder: (_) => BarcodeScannerScreen(
        onCode: (code) async {
          try {
            final item = await _viewModel.addBarcode(code);
            if (item == null) return (message: l10n.barcodeNotFound(code), ok: false);
            final qty = formatQuantity(_viewModel.quantityOf(item.code), locale);
            return (message: '${l10n.scannedAdded(item.name)} · $qty', ok: true);
          } on NetworkException {
            return (message: l10n.networkError, ok: false);
          }
        },
      ),
    ));
  }

  Future<void> _search() async {
    final code = await showModalBottomSheet<String>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => const _ItemSearchSheet(),
    );
    if (code != null) await _viewModel.addItemCode(code);
  }

  Future<void> _confirm(Warehouse fallback) async {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final messenger = ScaffoldMessenger.of(context);
    try {
      final result = await _viewModel.submit(fallbackWarehouse: fallback, notes: _notes.text);
      messenger.showSnackBar(SnackBar(
        content: Text('${l10n.receiptDone(result.number)} · ${formatPrice(result.total, locale)}'),
      ));
      if (mounted) context.pop();
    } on ValidationException catch (e) {
      if (!mounted) return;
      await showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          content: Text(e.message),
          actions: [TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('OK'))],
        ),
      );
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(e is NetworkException ? l10n.networkError : l10n.genericError)));
    }
  }

  Future<bool> _confirmDiscard() async {
    final l10n = AppLocalizations.of(context);
    final leave = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.discardReceiptTitle),
        content: Text(l10n.discardReceiptMessage),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(false), child: Text(l10n.cancel)),
          TextButton(onPressed: () => Navigator.of(context).pop(true), child: Text(l10n.discard)),
        ],
      ),
    );
    return leave ?? false;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(receiptViewModelProvider);
    final warehouses = ref.watch(warehousesProvider);

    return PopScope(
      // con delle righe non confermate si chiede prima di uscire
      canPop: state.lines.isEmpty,
      onPopInvokedWithResult: (didPop, _) async {
        if (didPop) return;
        if (await _confirmDiscard() && context.mounted) Navigator.of(context).pop();
      },
      child: Scaffold(
        appBar: AppBar(title: Text(l10n.receiptTitle)),
        body: warehouses.when(
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(warehousesProvider)),
          data: (list) {
            final selected = state.warehouse ?? (list.isEmpty ? null : list.first);
            return Column(
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
                  child: DropdownButtonFormField<Warehouse>(
                    initialValue: selected,
                    decoration: InputDecoration(labelText: l10n.receiptWarehouse, border: const OutlineInputBorder()),
                    items: [for (final w in list) DropdownMenuItem(value: w, child: Text(w.name))],
                    onChanged: (w) => w == null ? null : _viewModel.selectWarehouse(w),
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  child: Row(
                    children: [
                      Expanded(
                        child: FilledButton.tonalIcon(
                          onPressed: _scan,
                          icon: const Icon(Icons.qr_code_scanner),
                          label: Text(l10n.scanShort),
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: _search,
                          icon: const Icon(Icons.search),
                          label: Text(l10n.searchItem),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 8),
                Expanded(
                  child: state.lines.isEmpty
                      ? Center(
                          child: Padding(
                            padding: const EdgeInsets.all(32),
                            child: Text(l10n.receiptEmpty, textAlign: TextAlign.center),
                          ),
                        )
                      : ListView(
                          padding: const EdgeInsets.only(bottom: 16),
                          children: [
                            for (final (index, line) in state.lines.indexed)
                              _LineCard(
                                key: ValueKey('${line.itemCode}|${line.uom}'),
                                line: line,
                                onQuantity: (q) => _viewModel.setQuantity(index, q),
                                onStep: (delta) => _viewModel.changeQuantity(index, delta),
                                onUnit: (u) => _viewModel.setUnit(index, u),
                                onCost: (c) => _viewModel.setUnitCost(index, c),
                                onRemove: () => _viewModel.remove(index),
                              ),
                            Padding(
                              padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                              child: TextField(
                                controller: _notes,
                                decoration: InputDecoration(labelText: l10n.receiptNotes, border: const OutlineInputBorder()),
                                maxLines: 2,
                              ),
                            ),
                          ],
                        ),
                ),
                SafeArea(
                  top: false,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                    child: SizedBox(
                      width: double.infinity,
                      child: FilledButton.icon(
                        onPressed: state.lines.isEmpty || state.saving || selected == null
                            ? null
                            : () => _confirm(selected),
                        icon: state.saving
                            ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                            : const Icon(Icons.check),
                        label: Text(l10n.confirmReceipt(state.lines.length)),
                      ),
                    ),
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}

/// Una riga del carico: quantità con − e +, unità (se ci sono confezioni), costo.
class _LineCard extends StatefulWidget {
  const _LineCard({
    super.key,
    required this.line,
    required this.onQuantity,
    required this.onStep,
    required this.onUnit,
    required this.onCost,
    required this.onRemove,
  });

  final ReceiptLine line;
  final ValueChanged<double> onQuantity;
  final ValueChanged<double> onStep;
  final ValueChanged<String> onUnit;
  final ValueChanged<double?> onCost;
  final VoidCallback onRemove;

  @override
  State<_LineCard> createState() => _LineCardState();
}

class _LineCardState extends State<_LineCard> {
  late final _qty = TextEditingController(text: _plain(widget.line.quantity));
  late final _cost = TextEditingController(text: widget.line.unitCost == null ? '' : _plain(widget.line.unitCost!));

  static String _plain(double v) => v == v.roundToDouble() ? v.toInt().toString() : v.toString();

  /// "2,5" e "2.5" valgono uguale.
  static double? _parse(String text) => double.tryParse(text.trim().replaceAll(',', '.'));

  @override
  void didUpdateWidget(_LineCard old) {
    super.didUpdateWidget(old);
    // la quantità può cambiare da fuori (stesso codice letto di nuovo)
    if (_parse(_qty.text) != widget.line.quantity) _qty.text = _plain(widget.line.quantity);
  }

  @override
  void dispose() {
    _qty.dispose();
    _cost.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final line = widget.line;
    final numbers = [FilteringTextInputFormatter.allow(RegExp(r'[0-9.,]'))];

    return Card(
      margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 8, 12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(line.itemName, style: Theme.of(context).textTheme.titleMedium),
                      Text(line.itemCode, style: Theme.of(context).textTheme.bodySmall),
                    ],
                  ),
                ),
                IconButton(tooltip: l10n.removeLine, icon: const Icon(Icons.close), onPressed: widget.onRemove),
              ],
            ),
            const SizedBox(height: 8),
            Row(
              children: [
                IconButton.outlined(onPressed: () => widget.onStep(-1), icon: const Icon(Icons.remove)),
                SizedBox(
                  width: 72,
                  child: TextField(
                    controller: _qty,
                    textAlign: TextAlign.center,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    inputFormatters: numbers,
                    decoration: InputDecoration(labelText: l10n.quantity, isDense: true),
                    onChanged: (text) {
                      final value = _parse(text);
                      if (value != null) widget.onQuantity(value);
                    },
                  ),
                ),
                IconButton.outlined(onPressed: () => widget.onStep(1), icon: const Icon(Icons.add)),
                const SizedBox(width: 12),
                if (line.units.length > 1)
                  DropdownButton<String>(
                    value: line.uom,
                    items: [for (final u in line.units) DropdownMenuItem(value: u, child: Text(u))],
                    onChanged: (u) => u == null ? null : widget.onUnit(u),
                  )
                else
                  Text(line.uom),
              ],
            ),
            // il costo su una riga sua: sui telefoni stretti non si taglia
            Padding(
              padding: const EdgeInsets.only(right: 8, top: 4),
              child: TextField(
                controller: _cost,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                inputFormatters: numbers,
                decoration: InputDecoration(
                  labelText: l10n.unitCostOptional,
                  hintText: l10n.costAuto,
                  isDense: true,
                ),
                onChanged: (text) => widget.onCost(text.trim().isEmpty ? null : _parse(text)),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Ricerca di un articolo da aggiungere al carico.
class _ItemSearchSheet extends ConsumerStatefulWidget {
  const _ItemSearchSheet();

  @override
  ConsumerState<_ItemSearchSheet> createState() => _ItemSearchSheetState();
}

class _ItemSearchSheetState extends ConsumerState<_ItemSearchSheet> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final items = ref.watch(stockItemsProvider(_query));

    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SizedBox(
        height: MediaQuery.sizeOf(context).height * 0.75,
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.all(16),
              child: TextField(
                autofocus: true,
                decoration: InputDecoration(
                  hintText: l10n.stockSearchHint,
                  prefixIcon: const Icon(Icons.search),
                  border: const OutlineInputBorder(),
                ),
                onSubmitted: (value) => setState(() => _query = value.trim()),
                onChanged: (value) {
                  // si cerca da 2 lettere in su, o a campo vuoto (tutti)
                  if (value.trim().length >= 2 || value.trim().isEmpty) setState(() => _query = value.trim());
                },
              ),
            ),
            Expanded(
              child: items.when(
                loading: () => const Center(child: CircularProgressIndicator()),
                error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(stockItemsProvider(_query))),
                data: (rows) => rows.isEmpty
                    ? Center(child: Text(l10n.noItems))
                    : ListView.builder(
                        itemCount: rows.length,
                        itemBuilder: (context, index) {
                          final item = rows[index];
                          return ListTile(
                            title: Text(item.name),
                            subtitle: Text(item.code),
                            trailing: Text('${formatQuantity(item.quantity, locale)} ${item.stockUom}'),
                            onTap: () => Navigator.of(context).pop(item.code),
                          );
                        },
                      ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
