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
      // A ogni richiesta chiede alla sessione il backend del negozio e un
      // token valido: se è scaduto la sessione lo rinnova prima.
      ? HttpProductRepository(ref.watch(apiClientProvider), ({bool forceRenew = false}) async {
          final token = await ref.read(sessionProvider.notifier).validAccessToken(force: forceRenew);
          return (baseUrl: ref.read(sessionProvider)?.tenant.apiBaseUrl, token: token);
        })
      : FakeProductRepository(ref.watch(fakeBackendProvider)),
);
