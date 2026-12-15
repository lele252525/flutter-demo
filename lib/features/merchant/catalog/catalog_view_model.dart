import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/product_repository.dart';

/// ViewModel del catalogo lato commerciante: tutti i prodotti, anche i nascosti.
/// (MVP: aggiungi, modifica, nascondi, elimina, importa da CSV)
class MerchantCatalogViewModel extends AsyncNotifier<List<Product>> {
  @override
  Future<List<Product>> build() async {
    final session = ref.watch(sessionProvider);
    if (session == null) return const [];
    return ref.watch(productRepositoryProvider).getAllProducts(session.tenant.id);
  }

  Future<void> refresh() async {
    ref.invalidateSelf();
    await future;
  }
}

final merchantCatalogViewModelProvider =
    AsyncNotifierProvider.autoDispose<MerchantCatalogViewModel, List<Product>>(
      MerchantCatalogViewModel.new,
    );
