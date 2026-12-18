import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/barcode_scanner_screen.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/selling_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/features/merchant/selling/selling_providers.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Prepara e spedisci: la merce di un ordine esce con il DDT.
///
/// Le quantità partono da quello che manca da consegnare (fermandosi alla giacenza);
/// si correggono a mano oppure si azzerano e si "prelevano" con lo scanner, un'unità
/// per lettura. Sotto: chi fa il trasporto, colli e peso. Emesso, il DDT prende il numero
/// e la merce esce dal magazzino; i lotti che scadono prima escono per primi.
class ShipGoodsScreen extends ConsumerStatefulWidget {
  const ShipGoodsScreen({super.key, required this.order});

  final String order;

  @override
  ConsumerState<ShipGoodsScreen> createState() => _ShipGoodsScreenState();
}

class _ShipGoodsScreenState extends ConsumerState<ShipGoodsScreen> {
  static const _transportBy = ['Mittente', 'Destinatario', 'Vettore'];

  final _carrier = TextEditingController();
  final _packages = TextEditingController();
  final _weight = TextEditingController();
  final _appearance = TextEditingController();
  String _by = 'Mittente';

  /// Quantità da spedire per riga d'ordine (null finché l'ordine non è caricato).
  Map<String, double>? _qty;
  bool _busy = false;

  @override
  void dispose() {
    _carrier.dispose();
    _packages.dispose();
    _weight.dispose();
    _appearance.dispose();
    super.dispose();
  }

  /// Quanto si può spedire di una riga: quello che manca, ma non più della giacenza.
  static double _proposed(SalesOrderLine l) {
    final available = l.conversionFactor <= 0 ? 0.0 : l.actualQty / l.conversionFactor;
    final q = l.pendingQty < available ? l.pendingQty : available;
    return q <= 0 ? 0 : q.floorToDouble() == q ? q : double.parse(q.toStringAsFixed(3));
  }

  bool _hasSerial(String itemCode) => ref.watch(itemDetailProvider(itemCode)).value?.hasSerial ?? false;

  void _fill(SalesOrder order, {required bool all}) =>
      setState(() => _qty = {for (final l in order.pendingLines) l.id: all ? _proposed(l) : 0});

  void _change(String line, double delta) => setState(() {
        final next = (_qty![line] ?? 0) + delta;
        _qty![line] = next < 0 ? 0 : next;
      });

  Future<void> _scan(SalesOrder order) async {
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
            if ((_qty![line.id] ?? 0) >= line.pendingQty) {
              return (message: l10n.alreadyPicked(item.name), ok: false);
            }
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

  Future<void> _submit(SalesOrder order) async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final router = GoRouter.of(context);
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.confirmShipment),
        content: Text(l10n.confirmShipmentMessage),
        actions: [
          TextButton(onPressed: () => Navigator.of(context).pop(false), child: Text(l10n.cancel)),
          FilledButton(onPressed: () => Navigator.of(context).pop(true), child: Text(l10n.confirmShipment)),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    setState(() => _busy = true);
    try {
      final lines = [
        for (final l in order.pendingLines)
          if ((_qty![l.id] ?? 0) > 0) ShipLine(itemCode: l.itemCode, qty: _qty![l.id]!, uom: l.uom, orderLine: l.id),
      ];
      final note = await ref.read(sellingRepositoryProvider).ship(
            widget.order,
            lines,
            shipment: Shipment(
              transportBy: _by,
              carrier: _carrier.text,
              packages: int.tryParse(_packages.text.trim()),
              grossWeight: double.tryParse(_weight.text.trim().replaceAll(',', '.')),
              goodsAppearance: _appearance.text,
            ),
          );
      refreshSelling(ref);
      messenger.showSnackBar(SnackBar(content: Text(l10n.goodsShipped(note.name))));
      router.pushReplacement(Routes.deliveryNote(note.name));
    } on AppException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final order = ref.watch(salesOrderProvider(widget.order));
    // la prima volta le quantità partono da quello che manca (fin dove c'è merce)
    if (_qty == null && order.value != null) {
      _qty = {for (final l in order.value!.pendingLines) l.id: _proposed(l)};
    }
    final o = order.value;
    final open = o != null && o.status.toShip && o.pendingLines.isNotEmpty;
    final total = _qty?.values.fold(0.0, (a, b) => a + b) ?? 0;
    final serial = o?.pendingLines.where((l) => (_qty?[l.id] ?? 0) > 0 && _hasSerial(l.itemCode)).firstOrNull;
    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.shipGoods),
        actions: [
          if (open)
            IconButton(
              key: const Key('scan-shipment'),
              tooltip: l10n.scanBarcode,
              icon: const Icon(Icons.qr_code_scanner),
              onPressed: () => _scan(o),
            ),
        ],
      ),
      body: order.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(salesOrderProvider(widget.order))),
        data: (o) => !(o.status.toShip && o.pendingLines.isNotEmpty)
            ? Center(
                child: Padding(
                    padding: const EdgeInsets.all(24), child: Text(l10n.nothingToShip, textAlign: TextAlign.center)))
            : _body(context, o),
      ),
      bottomNavigationBar: !open
          ? null
          : SafeArea(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (serial != null)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 6),
                        child: Text(l10n.serialsShipOnWeb(serial.itemName),
                            style: TextStyle(color: Theme.of(context).colorScheme.error)),
                      ),
                    FilledButton.icon(
                      key: const Key('confirm-shipment'),
                      onPressed: _busy || total <= 0 || serial != null ? null : () => _submit(o),
                      icon: const Icon(Icons.check),
                      label: Text(l10n.confirmShipment),
                    ),
                  ],
                ),
              ),
            ),
    );
  }

  Widget _body(BuildContext context, SalesOrder o) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      children: [
        Text('${o.customerName} · ${o.name}', style: theme.textTheme.titleMedium),
        const SizedBox(height: 8),
        Wrap(spacing: 8, children: [
          ActionChip(
            avatar: const Icon(Icons.done_all, size: 18),
            label: Text(l10n.allToShip),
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
        for (final l in o.pendingLines)
          ListTile(
            key: Key('ship-${l.itemCode}'),
            contentPadding: EdgeInsets.zero,
            title: Text(l.itemName),
            subtitle: Text(
              [
                l10n.pendingToDeliver('${formatQuantity(l.pendingQty, locale)} ${l.uom}'),
                l10n.stockNowShort('${formatQuantity(l.actualQty, locale)} ${l.stockUom}'),
                if (l.uom != l.stockUom) '1 ${l.uom} = ${formatQuantity(l.conversionFactor, locale)} ${l.stockUom}',
              ].join(' · '),
              style: l.shortage ? TextStyle(color: scheme.error) : null,
            ),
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
                      color: (_qty![l.id] ?? 0) > l.pendingQty ? scheme.error : null,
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
        const SizedBox(height: 16),
        Text(l10n.transportSection, style: theme.textTheme.titleMedium),
        const SizedBox(height: 8),
        SegmentedButton<String>(
          key: const Key('transport-by'),
          segments: [
            for (final by in _transportBy)
              ButtonSegment(
                value: by,
                label: Text(switch (by) {
                  'Destinatario' => l10n.transportByRecipient,
                  'Vettore' => l10n.transportByCarrier,
                  _ => l10n.transportBySender,
                }),
              ),
          ],
          selected: {_by},
          onSelectionChanged: (s) => setState(() => _by = s.first),
        ),
        if (_by == 'Vettore') ...[
          const SizedBox(height: 12),
          TextField(
            key: const Key('carrier'),
            controller: _carrier,
            decoration: InputDecoration(labelText: l10n.carrierLabel, border: const OutlineInputBorder()),
          ),
        ],
        const SizedBox(height: 12),
        Row(children: [
          Expanded(
            child: TextField(
              key: const Key('packages'),
              controller: _packages,
              keyboardType: TextInputType.number,
              decoration: InputDecoration(labelText: l10n.packagesLabel, border: const OutlineInputBorder()),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: TextField(
              key: const Key('gross-weight'),
              controller: _weight,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: l10n.grossWeightLabel, border: const OutlineInputBorder()),
            ),
          ),
        ]),
        const SizedBox(height: 12),
        TextField(
          controller: _appearance,
          decoration: InputDecoration(
              labelText: l10n.goodsAppearanceLabel, hintText: l10n.goodsAppearanceHint, border: const OutlineInputBorder()),
        ),
        const SizedBox(height: 12),
        Text(l10n.shipHint, style: theme.textTheme.bodySmall),
      ],
    );
  }
}
