import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';

/// Articoli con giacenza per una ricerca ("" = tutti).
/// `family`: un risultato in memoria per ogni testo cercato (≈ una cache per parametro).
final stockItemsProvider = FutureProvider.autoDispose.family<List<StockItem>, String>(
  (ref, query) => ref.watch(stockRepositoryProvider).searchItems(query: query),
);

/// Articoli per ricerca e filtro (Sottoscorta, Modelli…). Il parametro è un record:
/// due ricerche uguali condividono lo stesso risultato.
final filteredItemsProvider =
    FutureProvider.autoDispose.family<List<StockItem>, ({String query, StockFilter filter})>(
  (ref, args) => ref.watch(stockRepositoryProvider).searchItems(query: args.query, filter: args.filter),
);

/// Lotti in scadenza (e scaduti) con merce.
final expiringBatchesProvider = FutureProvider.autoDispose<List<BatchStock>>(
  (ref) => ref.watch(stockRepositoryProvider).expiringBatches(),
);

/// Scheda di un articolo.
final itemDetailProvider = FutureProvider.autoDispose.family<ItemDetail, String>(
  (ref, code) => ref.watch(stockRepositoryProvider).item(code),
);

/// Ultimi movimenti di un articolo.
final itemMovementsProvider = FutureProvider.autoDispose.family<List<StockMovement>, String>(
  (ref, code) => ref.watch(stockRepositoryProvider).movements(code),
);

/// Magazzini in cui si può caricare.
final warehousesProvider = FutureProvider.autoDispose<List<Warehouse>>(
  (ref) => ref.watch(stockRepositoryProvider).warehouses(),
);

/// Dopo un carico i dati del magazzino sono cambiati: si buttano le copie in memoria.
void refreshStock(Ref ref) {
  ref.invalidate(stockItemsProvider);
  ref.invalidate(filteredItemsProvider);
  ref.invalidate(expiringBatchesProvider);
  ref.invalidate(itemDetailProvider);
  ref.invalidate(itemMovementsProvider);
}
