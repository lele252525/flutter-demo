import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/repositories/fake/fake_tenant_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Contratto per i negozi (≈ interface in Java).
/// ViewModel e test dipendono da questa interfaccia, non dall'implementazione.
abstract interface class TenantRepository {
  /// Trova il negozio con [code] e collega l'utente come cliente.
  /// Lancia TenantNotFoundException se il codice non esiste.
  Future<Tenant> joinByCode(String code);
}

/// Quale implementazione usare (≈ @Bean in Spring).
/// Oggi quella finta; con Supabase basterà cambiare questa riga.
final tenantRepositoryProvider = Provider<TenantRepository>(
  (ref) => FakeTenantRepository(ref.watch(fakeBackendProvider)),
);
