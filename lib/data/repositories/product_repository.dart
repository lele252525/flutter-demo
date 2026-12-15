import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/fake/fake_product_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Contratto per i prodotti del catalogo.
abstract interface class ProductRepository {
  /// Prodotti visibili ai clienti.
  Future<List<Product>> getVisibleProducts(String tenantId);

  /// Tutti i prodotti, anche quelli nascosti (per titolare e staff).
  Future<List<Product>> getAllProducts(String tenantId);
}

final productRepositoryProvider = Provider<ProductRepository>(
  (ref) => FakeProductRepository(ref.watch(fakeBackendProvider)),
);
