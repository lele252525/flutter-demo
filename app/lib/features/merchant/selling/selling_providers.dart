import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/selling_repository.dart';
import 'package:app_negozi/features/merchant/stock/stock_providers.dart';

/// Ordini dei clienti per filtro (da consegnare, in ritardo, bozze, tutti).
final salesOrdersProvider = FutureProvider.autoDispose.family<List<SalesOrderSummary>, SalesOrderFilter>(
  (ref, filter) => ref.watch(sellingRepositoryProvider).salesOrders(filter: filter),
);

final salesOrderProvider = FutureProvider.autoDispose.family<SalesOrder, String>(
  (ref, name) => ref.watch(sellingRepositoryProvider).salesOrder(name),
);

/// DDT e resi per filtro.
final deliveryNotesProvider = FutureProvider.autoDispose.family<List<DeliveryNoteSummary>, DeliveryNoteFilter>(
  (ref, filter) => ref.watch(sellingRepositoryProvider).deliveryNotes(filter: filter),
);

final deliveryNoteProvider = FutureProvider.autoDispose.family<DeliveryNote, String>(
  (ref, name) => ref.watch(sellingRepositoryProvider).deliveryNote(name),
);

/// Clienti per una ricerca ("" = tutti).
final customersProvider = FutureProvider.autoDispose.family<List<CustomerSummary>, String>(
  (ref, query) => ref.watch(sellingRepositoryProvider).customers(query: query),
);

final customerProvider = FutureProvider.autoDispose.family<Customer, String>(
  (ref, name) => ref.watch(sellingRepositoryProvider).customer(name),
);

/// Tutti gli ordini di un cliente.
final customerOrdersProvider = FutureProvider.autoDispose.family<List<SalesOrderSummary>, String>(
  (ref, name) => ref.watch(sellingRepositoryProvider).salesOrders(filter: SalesOrderFilter.all, customer: name),
);

/// I DDT di un cliente.
final customerDeliveryNotesProvider = FutureProvider.autoDispose.family<List<DeliveryNoteSummary>, String>(
  (ref, name) => ref.watch(sellingRepositoryProvider).deliveryNotes(customer: name),
);

/// Dopo una spedizione o una conferma cambiano ordini, DDT e giacenze: si buttano le copie in memoria.
void refreshSelling(WidgetRef ref) {
  ref.invalidate(salesOrdersProvider);
  ref.invalidate(salesOrderProvider);
  ref.invalidate(deliveryNotesProvider);
  ref.invalidate(deliveryNoteProvider);
  ref.invalidate(customersProvider);
  ref.invalidate(customerOrdersProvider);
  ref.invalidate(customerDeliveryNotesProvider);
  ref.invalidate(stockItemsProvider);
  ref.invalidate(filteredItemsProvider);
  ref.invalidate(itemDetailProvider);
  ref.invalidate(itemMovementsProvider);
}
