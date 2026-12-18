import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/buying_repository.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Ordini ai fornitori per filtro (da ricevere, in ritardo, bozze, tutti).
final purchaseOrdersProvider = FutureProvider.autoDispose.family<List<PurchaseOrderSummary>, PurchaseOrderFilter>(
  (ref, filter) => ref.watch(buyingRepositoryProvider).purchaseOrders(filter: filter),
);

final purchaseOrderProvider = FutureProvider.autoDispose.family<PurchaseOrder, String>(
  (ref, name) => ref.watch(buyingRepositoryProvider).purchaseOrder(name),
);

/// Fornitori per una ricerca ("" = tutti).
final suppliersProvider = FutureProvider.autoDispose.family<List<SupplierSummary>, String>(
  (ref, query) => ref.watch(buyingRepositoryProvider).suppliers(query: query),
);

final supplierProvider = FutureProvider.autoDispose.family<Supplier, String>(
  (ref, name) => ref.watch(buyingRepositoryProvider).supplier(name),
);

final supplierItemsProvider = FutureProvider.autoDispose.family<List<ItemSupplier>, String>(
  (ref, name) => ref.watch(buyingRepositoryProvider).supplierItems(name),
);

/// Tutti gli ordini di un fornitore.
final supplierOrdersProvider = FutureProvider.autoDispose.family<List<PurchaseOrderSummary>, String>(
  (ref, name) => ref.watch(buyingRepositoryProvider).purchaseOrders(filter: PurchaseOrderFilter.all, supplier: name),
);

/// Cosa ordinare (sotto il livello di riordino).
final purchaseProposalsProvider = FutureProvider.autoDispose<List<PurchaseProposal>>(
  (ref) => ref.watch(buyingRepositoryProvider).proposals(),
);

/// Dopo un ricevimento o un ordine nuovo cambiano ordini e giacenze: si buttano le copie in memoria.
void refreshPurchasing(WidgetRef ref) {
  ref.invalidate(purchaseOrdersProvider);
  ref.invalidate(purchaseOrderProvider);
  ref.invalidate(supplierOrdersProvider);
  ref.invalidate(suppliersProvider);
  ref.invalidate(purchaseProposalsProvider);
  ref.invalidate(stockItemsProvider);
  ref.invalidate(filteredItemsProvider);
  ref.invalidate(itemDetailProvider);
  ref.invalidate(itemMovementsProvider);
}
