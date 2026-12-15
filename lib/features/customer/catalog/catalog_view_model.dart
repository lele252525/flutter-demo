import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/product_repository.dart';

/// ViewModel della vetrina: carica i prodotti visibili del negozio attivo.
/// AsyncNotifier gestisce da solo gli stati caricamento / dati / errore.
class CustomerCatalogViewModel extends AsyncNotifier<List<Product>> {
  @override
  Future<List<Product>> build() async {
    final session = ref.watch(sessionProvider);
    if (session == null) return const [];
    return ref.watch(productRepositoryProvider).getVisibleProducts(session.tenant.id);
  }

  /// Ricarica i prodotti (es. "trascina per aggiornare").
  Future<void> refresh() async {
    ref.invalidateSelf();
    await future;
  }
}

final customerCatalogViewModelProvider =
    AsyncNotifierProvider.autoDispose<CustomerCatalogViewModel, List<Product>>(
      CustomerCatalogViewModel.new,
    );
