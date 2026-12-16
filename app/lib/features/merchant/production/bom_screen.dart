import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';
import 'package:app_negozi/core/utils/formatters.dart';
import 'package:app_negozi/core/widgets/error_view.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/manufacturing_repository.dart';
import 'package:app_negozi/features/merchant/production/production_providers.dart';
import 'package:app_negozi/features/merchant/production/production_screen.dart';

/// Scheda di una distinta base: costo standard, componenti, fasi, materiali per
/// categoria e il pulsante "Produci" (si vede cosa serve e si registra la produzione).
class BomScreen extends ConsumerWidget {
  const BomScreen({super.key, required this.name});

  final String name;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final bom = ref.watch(bomDetailProvider(name));
    return Scaffold(
      appBar: AppBar(title: Text(bom.value?.itemName ?? name)),
      floatingActionButton: bom.value?.canProduce ?? false
          ? FloatingActionButton.extended(
              onPressed: () => showModalBottomSheet<void>(
                context: context,
                isScrollControlled: true,
                showDragHandle: true,
                builder: (_) => ProduceSheet(bom: bom.value!),
              ),
              icon: const Icon(Icons.precision_manufacturing_outlined),
              label: Text(l10n.produce),
            )
          : null,
      body: bom.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(bomDetailProvider(name))),
        data: (b) => _BomBody(bom: b),
      ),
    );
  }
}

class _BomBody extends ConsumerWidget {
  const _BomBody({required this.bom});

  final BomDetail bom;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final (status, color) = bomStatusLabel(l10n, scheme, bom.status);
    final costs = ref.watch(bomCostsProvider(bom.name));

    return RefreshIndicator(
      onRefresh: () async {
        ref.invalidate(bomCostsProvider(bom.name));
        return ref.refresh(bomDetailProvider(bom.name).future);
      },
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
        children: [
          Text('${bom.name} · ${l10n.bomVersion(bom.version)}', style: theme.textTheme.bodySmall),
          const SizedBox(height: 4),
          Wrap(spacing: 8, children: [
            Chip(label: Text(status), labelStyle: TextStyle(color: color)),
            if (bom.configurable) Chip(label: Text(l10n.configurableBadge)),
          ]),
          if (bom.description != null) Text(bom.description!),
          if (bom.status != BomStatus.released) _Note(text: l10n.draftBomNote, color: scheme.tertiary),
          if (bom.configurable && bom.canProduce) _Note(text: l10n.configurableNote, color: scheme.primary),
          const SizedBox(height: 8),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(l10n.standardCostPerPiece, style: theme.textTheme.labelLarge),
                  Text(formatPrice(bom.standardCost, locale), style: theme.textTheme.headlineMedium),
                  const SizedBox(height: 8),
                  Wrap(spacing: 24, runSpacing: 8, children: [
                    _Fact(label: l10n.materialsLabel, value: formatPrice(bom.materialCostPerUnit, locale)),
                    _Fact(label: l10n.labourLabel, value: formatPrice(bom.labourCostPerUnit, locale)),
                    _Fact(
                      label: l10n.timePerPiece,
                      value: l10n.minutesShort(formatQuantity(bom.minutesPerUnit, locale)),
                    ),
                  ]),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          Text(l10n.bomComponents('${formatQuantity(bom.quantity, locale)} ${bom.stockUom}'),
              style: theme.textTheme.titleMedium),
          for (final r in bom.rows)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(r.itemName),
              subtitle: Text([
                r.itemCode,
                if (r.variantGroup != null)
                  '${l10n.alternativeComponent(r.variantGroup!)}${r.isDefault ? ' ✓' : ''}',
                if (r.isOptional) l10n.optionalComponent,
                if (r.scrapPct > 0) l10n.scrapPercent(formatQuantity(r.scrapPct, locale)),
                if (r.parameter != null) '× ${r.parameter}',
              ].join(' · ')),
              trailing: Text('${formatQuantity(r.qty, locale)} ${r.uom}', style: theme.textTheme.titleMedium),
            ),
          if (bom.operations.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(l10n.bomOperations, style: theme.textTheme.titleMedium),
            for (final (i, o) in bom.operations.indexed)
              ListTile(
                contentPadding: EdgeInsets.zero,
                leading: CircleAvatar(radius: 14, child: Text('${i + 1}')),
                title: Text(o.description ?? o.workstation),
                subtitle: Text(o.workstation),
                trailing: Text(
                  [
                    if (o.setupTime > 0) '${l10n.minutesShort(formatQuantity(o.setupTime, locale))} +',
                    '${l10n.minutesShort(formatQuantity(o.timePerUnit, locale))}/${bom.stockUom}',
                  ].join(' '),
                ),
              ),
          ],
          if (costs.value case final c? when c.byCategory.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(l10n.costsByCategory, style: theme.textTheme.titleMedium),
            const SizedBox(height: 8),
            for (final cat in c.byCategory)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(children: [
                      Expanded(child: Text(cat.description)),
                      Text('${formatPrice(cat.cost, locale)} · ${formatQuantity(cat.percent, locale)} %'),
                    ]),
                    const SizedBox(height: 4),
                    LinearProgressIndicator(value: cat.percent / 100),
                  ],
                ),
              ),
          ],
        ],
      ),
    );
  }
}

class _Fact extends StatelessWidget {
  const _Fact({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: Theme.of(context).textTheme.bodySmall),
          Text(value, style: Theme.of(context).textTheme.titleMedium),
        ],
      );
}

class _Note extends StatelessWidget {
  const _Note({required this.text, required this.color});

  final String text;
  final Color color;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 8),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Icon(Icons.info_outline, size: 18, color: color),
          const SizedBox(width: 8),
          Expanded(child: Text(text)),
        ]),
      );
}

/// Foglio "Produci": quantità, cosa serve (aggiornato mentre si scrive) e i due pulsanti.
class ProduceSheet extends ConsumerStatefulWidget {
  const ProduceSheet({super.key, required this.bom});

  final BomDetail bom;

  @override
  ConsumerState<ProduceSheet> createState() => _ProduceSheetState();
}

class _ProduceSheetState extends ConsumerState<ProduceSheet> {
  late final _quantity = TextEditingController(text: '1');
  double _qty = 1;
  bool _busy = false;

  @override
  void dispose() {
    _quantity.dispose();
    super.dispose();
  }

  void _onChanged(String text) {
    final value = double.tryParse(text.replaceAll(',', '.'));
    if (value != null && value > 0) setState(() => _qty = value);
  }

  Future<void> _produce({required bool confirm}) async {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final router = GoRouter.of(context);
    setState(() => _busy = true);
    try {
      final order = await ref
          .read(manufacturingRepositoryProvider)
          .produce(widget.bom.name, _qty, confirm: confirm);
      refreshProduction(ref);
      if (!mounted) return;
      Navigator.of(context).pop();
      messenger.showSnackBar(SnackBar(
        content: Text(confirm ? l10n.productionRecorded(order.name) : l10n.draftOrderCreated(order.name)),
      ));
      router.push(Routes.workOrder(order.name));
    } on AppException catch (e) {
      if (!mounted) return;
      setState(() => _busy = false);
      messenger.showSnackBar(SnackBar(content: Text(errorText(l10n, e))));
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final args = (bom: widget.bom.name, quantity: _qty);
    final requirements = ref.watch(requirementsProvider(args));
    final producible = requirements.value?.producible ?? false;

    return Padding(
      padding: EdgeInsets.fromLTRB(16, 0, 16, 16 + MediaQuery.viewInsetsOf(context).bottom),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(widget.bom.itemName, style: Theme.of(context).textTheme.titleLarge),
          const SizedBox(height: 12),
          TextField(
            key: const Key('produce-quantity'),
            controller: _quantity,
            onChanged: _onChanged,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(
              labelText: l10n.quantityToProduce,
              suffixText: widget.bom.stockUom,
              border: const OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          Text(l10n.requirementsTitle, style: Theme.of(context).textTheme.titleMedium),
          ConstrainedBox(
            constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * 0.4),
            child: requirements.when(
              loading: () => const Padding(
                padding: EdgeInsets.all(16),
                child: Center(child: CircularProgressIndicator()),
              ),
              error: (error, _) => ErrorView(error: error, onRetry: () => ref.invalidate(requirementsProvider(args))),
              data: (r) => ListView(
                shrinkWrap: true,
                children: [
                  for (final c in r.components)
                    ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      leading: Icon(
                        c.shortage > 0 ? Icons.error_outline : Icons.check_circle_outline,
                        color: c.shortage > 0 ? scheme.error : scheme.primary,
                      ),
                      title: Text(c.itemName),
                      subtitle: Text([
                        l10n.requirementLine(
                          '${formatQuantity(c.required, locale)} ${c.stockUom}',
                          formatQuantity(c.stock, locale),
                        ),
                        if (c.reserved > 0) l10n.reservedLine(formatQuantity(c.reserved, locale)),
                      ].join(' · ')),
                      trailing: c.shortage > 0
                          ? Text(l10n.shortageLine(formatQuantity(c.shortage, locale)),
                              style: TextStyle(color: scheme.error))
                          : null,
                    ),
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 8),
                    child: Text(
                      r.producible ? l10n.allAvailable : l10n.somethingMissing,
                      style: TextStyle(color: r.producible ? scheme.primary : scheme.error),
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 8),
          FilledButton.icon(
            key: const Key('produce-now'),
            onPressed: _busy || !producible ? null : () => _produce(confirm: true),
            icon: const Icon(Icons.precision_manufacturing_outlined),
            label: Text(l10n.produceNow),
          ),
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: _busy ? null : () => _produce(confirm: false),
            child: Text(l10n.saveAsDraft),
          ),
        ],
      ),
    );
  }
}
