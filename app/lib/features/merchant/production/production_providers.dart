import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/manufacturing_repository.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Distinte base per una ricerca ("" = tutte).
final bomsProvider = FutureProvider.autoDispose.family<List<BomSummary>, String>(
  (ref, query) => ref.watch(manufacturingRepositoryProvider).boms(query: query),
);

/// Le distinte di un articolo (per la scheda articolo).
final bomsOfItemProvider = FutureProvider.autoDispose.family<List<BomSummary>, String>(
  (ref, code) => ref.watch(manufacturingRepositoryProvider).bomsOf(code),
);

/// Scheda di una distinta.
final bomDetailProvider = FutureProvider.autoDispose.family<BomDetail, String>(
  (ref, name) => ref.watch(manufacturingRepositoryProvider).bom(name),
);

/// Costi sul lotto standard, con i materiali per categoria.
final bomCostsProvider = FutureProvider.autoDispose.family<BomCosts, String>(
  (ref, name) => ref.watch(manufacturingRepositoryProvider).costs(name),
);

/// Fabbisogni per una quantità: il parametro è un record (distinta, quantità).
final requirementsProvider =
    FutureProvider.autoDispose.family<Requirements, ({String bom, double quantity})>(
  (ref, args) => ref.watch(manufacturingRepositoryProvider).requirements(args.bom, args.quantity),
);

/// Ordini di produzione, dal più recente.
final workOrdersProvider = FutureProvider.autoDispose<List<WorkOrderSummary>>(
  (ref) => ref.watch(manufacturingRepositoryProvider).workOrders(),
);

final workOrderProvider = FutureProvider.autoDispose.family<WorkOrder, String>(
  (ref, name) => ref.watch(manufacturingRepositoryProvider).workOrder(name),
);

/// Dopo una produzione cambiano giacenze, costi e ordini: si buttano le copie in memoria.
void refreshProduction(WidgetRef ref) {
  ref.invalidate(workOrdersProvider);
  ref.invalidate(workOrderProvider);
  ref.invalidate(requirementsProvider);
  ref.invalidate(bomDetailProvider);
  ref.invalidate(bomCostsProvider);
  ref.invalidate(stockItemsProvider);
  ref.invalidate(filteredItemsProvider);
  ref.invalidate(itemDetailProvider);
  ref.invalidate(itemMovementsProvider);
}
