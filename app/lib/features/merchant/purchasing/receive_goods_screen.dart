import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/barcode_scanner_screen.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/buying_repository.dart';
import 'package:app_negozi/data/models/stock.dart' show ItemDetail;
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/purchasing/purchasing_providers.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Ricevimento della merce di un ordine: le quantità partono da quello che manca;
/// si correggono a mano oppure si azzerano e si contano con lo scanner (ogni lettura
/// aggiunge un'unità della riga). Gli articoli a lotti chiedono lotto e scadenza,
/// come nel carico merce. Confermato, la merce entra subito in magazzino.
class ReceiveGoodsScreen extends ConsumerStatefulWidget {
  const ReceiveGoodsScreen({super.key, required this.order});

  final String order;

  @override
  ConsumerState<ReceiveGoodsScreen> createState() => _ReceiveGoodsScreenState();
}

class _ReceiveGoodsScreenState extends ConsumerState<ReceiveGoodsScreen> {
  final _deliveryNote = TextEditingController();

  /// Quantità arrivata per riga d'ordine (null finché l'ordine non è caricato).
  Map<String, double>? _qty;

  /// Lotto e scadenza per riga d'ordine (solo articoli a lotti).
  final _batch = <String, String>{};
  final _expiry = <String, DateTime>{};
  bool _busy = false;

  /// Scheda dell'articolo di una riga, se già caricata: dice se ha lotti o seriali.
  ItemDetail? _detail(String itemCode) => ref.watch(itemDetailProvider(itemCode)).value;

  /// Righe che arrivano ma a cui manca il lotto obbligatorio.
  List<PurchaseOrderLine> _missingBatch(PurchaseOrder order) => [
        for (final l in order.pendingLines)
          if (_detail(l.itemCode) case final d?
              when d.hasBatch && !d.autoBatch && (_qty?[l.id] ?? 0) > 0 && (_batch[l.id] ?? '').trim().isEmpty)
            l,
      ];

  @override
  void dispose() {
    _deliveryNote.dispose();
    super.dispose();
  }

  void _fill(PurchaseOrder order, {required bool all}) =>
      setState(() => _qty = {for (final l in order.pendingLines) l.id: all ? l.pendingQty : 0});

  void _change(String line, double delta) => setState(() {
        final next = (_qty![line] ?? 0) + delta;
        _qty![line] = next < 0 ? 0 : next;
      });

  Future<void> _scan(PurchaseOrder order) async {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final stock = ref.read(stockRepositoryProvider);
    await Navigator.of(context).push<void>(MaterialPageRoute(
      fullscreenDialog: true,
      builder: (_) => BarcodeScannerScreen(
        onCode: (code) async {
          try {
            final item = await stock.itemByBarcode(code);
            if (item == null) return (message: l10n.barcodeNotFound(code), ok: false);
            final line = order.pendingLines.where((l) => l.itemCode == item.code).firstOrNull;
            if (line == null) return (message: l10n.notInOrder(item.name), ok: false);
            _change(line.id, 1);
            return (
              message: l10n.scannedCount(item.name, formatQuantity(_qty![line.id] ?? 0, locale),
                  '${formatQuantity(line.pendingQty, locale)} ${line.uom}'),
              ok: true,
            );
          } on NetworkException {
            return (message: l10n.networkError, ok: false);
          }
        },
      ),
    ));
  }

  Future<void> _submit(PurchaseOrder order) async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final router = GoRouter.of(context);
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.confirmGoodsReceipt),
        content: Text(l10n.confirmGoodsReceiptMessage),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(false), child: Text(l10n.cancel)),
          FilledButton(onPressed: () => Navigator.of(context).pop(true), child: Text(l10n.confirmGoodsReceipt)),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    setState(() => _busy = true);
    try {
      final lines = [
        for (final l in order.pendingLines)
          if ((_qty![l.id] ?? 0) > 0)
            ReceiptLine(
              itemCode: l.itemCode,
              qty: _qty![l.id]!,
              uom: l.uom,
              rate: l.netRate,
              orderLine: l.id,
              warehouse: l.warehouse,
              batchNo: _batch[l.id],
              expiryDate: _expiry[l.id],
            ),
      ];
      final receipt = await ref.read(buyingRepositoryProvider).receive(widget.order, lines, deliveryNote: _deliveryNote.text);
      refreshPurchasing(ref);
      messenger.showSnackBar(SnackBar(content: Text(l10n.goodsReceived(receipt.name))));
      router.pop();
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final order = ref.watch(purchaseOrderProvider(widget.order));
    // la prima volta le quantità partono da quello che manca
    if (_qty == null && order.value != null) {
      _qty = {for (final l in order.value!.pendingLines) l.id: l.pendingQty};
    }
    final o = order.value;
    final total = _qty?.values.fold(0.0, (a, b) => a + b) ?? 0;
    final missing = o == null ? const <PurchaseOrderLine>[] : _missingBatch(o);
    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.receiveGoodsFromOrder),
        actions: [
          if (o != null && o.pendingLines.isNotEmpty)
            IconButton(
              key: const Key('scan-receipt'),
              tooltip: l10n.scanBarcode,
              icon: const Icon(Icons.qr_code_scanner),
              onPressed: () => _scan(o),
            ),
        ],
      ),
      body: order.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(purchaseOrderProvider(widget.order))),
        data: (o) => o.pendingLines.isEmpty || !o.isOpen
            ? Center(
                child: Padding(
                    padding: const EdgeInsets.all(24), child: Text(l10n.nothingToReceive, textAlign: TextAlign.center)))
            : _body(context, o),
      ),
      bottomNavigationBar: o == null || o.pendingLines.isEmpty || !o.isOpen
          ? null
          : SafeArea(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (missing.isNotEmpty)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 6),
                        child: Text(l10n.missingBatch(missing.first.itemName),
                            style: TextStyle(color: Theme.of(context).colorScheme.error)),
                      ),
                    FilledButton.icon(
                      key: const Key('confirm-receipt'),
                      onPressed: _busy || total <= 0 || missing.isNotEmpty ? null : () => _submit(o),
                      icon: const Icon(Icons.check),
                      label: Text(l10n.confirmGoodsReceipt),
                    ),
                  ],
                ),
              ),
            ),
    );
  }

  Widget _body(BuildContext context, PurchaseOrder o) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      children: [
        Text('${o.supplierName} · ${o.name}', style: theme.textTheme.titleMedium),
        const SizedBox(height: 12),
        TextField(
          key: const Key('delivery-note'),
          controller: _deliveryNote,
          decoration: InputDecoration(labelText: l10n.deliveryNoteLabel, border: const OutlineInputBorder()),
        ),
        const SizedBox(height: 8),
        Wrap(spacing: 8, children: [
          ActionChip(
            avatar: const Icon(Icons.done_all, size: 18),
            label: Text(l10n.allArrived),
            onPressed: () => _fill(o, all: true),
          ),
          ActionChip(
            key: const Key('reset-quantities'),
            avatar: const Icon(Icons.exposure_zero, size: 18),
            label: Text(l10n.resetQuantities),
            onPressed: () => _fill(o, all: false),
          ),
        ]),
        const SizedBox(height: 8),
        for (final l in o.pendingLines) ...[
          ListTile(
            key: Key('receive-${l.itemCode}'),
            contentPadding: EdgeInsets.zero,
            title: Text(l.itemName),
            subtitle: Text([
              l10n.pendingQty('${formatQuantity(l.pendingQty, locale)} ${l.uom}'),
              if (l.uom != l.stockUom) '1 ${l.uom} = ${formatQuantity(l.conversionFactor, locale)} ${l.stockUom}',
              formatPrice(l.netRate, locale),
            ].join(' · ')),
            trailing: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                IconButton(
                  tooltip: l10n.decrease,
                  icon: const Icon(Icons.remove_circle_outline),
                  onPressed: () => _change(l.id, -1),
                ),
                SizedBox(
                  width: 56,
                  child: Text(
                    formatQuantity(_qty![l.id] ?? 0, locale),
                    key: Key('qty-${l.itemCode}'),
                    textAlign: TextAlign.center,
                    style: theme.textTheme.titleMedium?.copyWith(
                      color: (_qty![l.id] ?? 0) > l.pendingQty ? theme.colorScheme.error : null,
                    ),
                  ),
                ),
                IconButton(
                  tooltip: l10n.increase,
                  icon: const Icon(Icons.add_circle_outline),
                  onPressed: () => _change(l.id, 1),
                ),
              ],
            ),
          ),
          if (_detail(l.itemCode) case final d? when d.hasBatch && (_qty![l.id] ?? 0) > 0)
            _BatchFields(
              key: Key('batch-${l.itemCode}'),
              auto: d.autoBatch,
              withExpiry: d.hasExpiry,
              batch: _batch[l.id],
              expiry: _expiry[l.id],
              onBatch: (v) => setState(() => v.isEmpty ? _batch.remove(l.id) : _batch[l.id] = v),
              onExpiry: (v) => setState(() => _expiry[l.id] = v),
            ),
          if (_detail(l.itemCode) case final d? when d.hasSerial && !d.autoSerial && (_qty![l.id] ?? 0) > 0)
            Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: Text(l10n.serialsOnWeb, style: TextStyle(color: theme.colorScheme.error)),
            ),
        ],
        const SizedBox(height: 8),
        Text(l10n.receiveHint, style: theme.textTheme.bodySmall),
      ],
    );
  }
}

/// Lotto (obbligatorio se l'articolo non li numera da solo) e scadenza di una riga.
class _BatchFields extends StatefulWidget {
  const _BatchFields({
    super.key,
    required this.auto,
    required this.withExpiry,
    required this.batch,
    required this.expiry,
    required this.onBatch,
    required this.onExpiry,
  });

  final bool auto;
  final bool withExpiry;
  final String? batch;
  final DateTime? expiry;
  final ValueChanged<String> onBatch;
  final ValueChanged<DateTime> onExpiry;

  @override
  State<_BatchFields> createState() => _BatchFieldsState();
}

class _BatchFieldsState extends State<_BatchFields> {
  late final _controller = TextEditingController(text: widget.batch ?? '');

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _pickExpiry() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: widget.expiry ?? now.add(const Duration(days: 180)),
      firstDate: now.subtract(const Duration(days: 365)),
      lastDate: DateTime(now.year + 15),
      helpText: AppLocalizations.of(context).chooseExpiry,
    );
    if (picked != null) widget.onExpiry(picked);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Expanded(
            child: TextField(
              controller: _controller,
              textCapitalization: TextCapitalization.characters,
              decoration: InputDecoration(
                labelText: l10n.batchLabel,
                hintText: widget.auto ? l10n.batchAutoHint : l10n.batchRequiredHint,
                isDense: true,
              ),
              onChanged: (text) => widget.onBatch(text.trim()),
            ),
          ),
          if (widget.withExpiry) ...[
            const SizedBox(width: 12),
            TextButton.icon(
              onPressed: _pickExpiry,
              icon: const Icon(Icons.event),
              label: Text(widget.expiry == null ? l10n.expiryDate : formatDate(widget.expiry!, locale)),
            ),
          ],
        ],
      ),
    );
  }
}
