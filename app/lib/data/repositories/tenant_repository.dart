import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/repositories/fake/fake_tenant_repository.dart';
import 'package:app_negozi/data/repositories/http/http_tenant_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Contratto per i negozi (≈ interface in Java).
/// ViewModel e test dipendono da questa interfaccia, non dall'implementazione.
abstract interface class TenantRepository {
  /// Trova il negozio con [code] e fa entrare l'utente come cliente (ospite).
  /// Lancia TenantNotFoundException se il codice non esiste.
  Future<SignedIn> joinByCode(String code);
}

/// Quale implementazione usare (≈ @Bean con @ConditionalOnProperty in Spring):
/// con AUTH_URL i server veri, altrimenti i dati finti.
final tenantRepositoryProvider = Provider<TenantRepository>(
  (ref) => AppConfig.useRealServers
      ? HttpTenantRepository(ref.watch(apiClientProvider), authUrl: AppConfig.authUrl)
      : FakeTenantRepository(ref.watch(fakeBackendProvider)),
);
