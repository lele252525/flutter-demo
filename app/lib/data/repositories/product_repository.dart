import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/fake/fake_product_repository.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Contratto per i prodotti del catalogo.
abstract interface class ProductRepository {
  /// Prodotti visibili ai clienti.
  Future<List<Product>> getVisibleProducts(String tenantId);

  /// Tutti i prodotti, anche quelli nascosti (per titolare e staff).
  Future<List<Product>> getAllProducts(String tenantId);
}

final productRepositoryProvider = Provider<ProductRepository>(
  (ref) => AppConfig.useRealServers
      // Il repository legge la sessione al momento della richiesta:
      // da lì prende il backend del negozio e il token.
      ? HttpProductRepository(ref.watch(apiClientProvider), () => ref.read(sessionProvider))
      : FakeProductRepository(ref.watch(fakeBackendProvider)),
);
