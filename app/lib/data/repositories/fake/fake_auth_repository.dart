import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/auth_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Login finto per la demo:
/// - un'email che inizia con "staff" entra come commesso, ogni altra come titolare;
/// - la password deve avere almeno 4 caratteri;
/// - si entra sempre in Ottica Rossi.
class FakeAuthRepository implements AuthRepository {
  FakeAuthRepository(this._backend);

  final FakeBackend _backend;

  @override
  Future<SignedIn> signInMerchant({
    required String email,
    required String password,
    String? storeCode,
  }) async {
    await _backend.simulateNetwork();
    final cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail.contains('@') || password.length < 4) {
      throw const InvalidCredentialsException();
    }
    final role = cleanEmail.startsWith('staff') ? UserRole.staff : UserRole.owner;
    final tenant = Tenant.fromJson(_backend.tenants.first);
    return (tenant: tenant, role: role, tokens: null);
  }

  // Con i dati finti non ci sono token: l'accesso non scade mai.
  @override
  Future<SignedIn> refresh(String refreshToken) async => throw const SessionExpiredException();

  @override
  Future<void> signOut(String refreshToken) async {}
}
