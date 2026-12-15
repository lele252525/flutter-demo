import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/tenant_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Implementazione finta di [TenantRepository] (≈ una classe "Impl" in Java).
class FakeTenantRepository implements TenantRepository {
  FakeTenantRepository(this._backend);

  final FakeBackend _backend;

  @override
  Future<SignedIn> joinByCode(String code) async {
    await _backend.simulateNetwork();
    final normalized = code.trim().toUpperCase();
    final json = _backend.tenants.where((t) => t['code'] == normalized).firstOrNull;
    if (json == null) throw TenantNotFoundException(normalized);
    return (tenant: Tenant.fromJson(json), role: UserRole.customer, accessToken: null);
  }
}
