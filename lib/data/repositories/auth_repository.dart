import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/fake/fake_auth_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Risultato del login di un commerciante: il negozio e il suo ruolo.
typedef MerchantSignIn = ({Tenant tenant, UserRole role});

/// Contratto per l'accesso di titolari e commessi.
abstract interface class AuthRepository {
  /// Lancia InvalidCredentialsException se le credenziali non sono valide.
  Future<MerchantSignIn> signInMerchant({required String email, required String password});
}

final authRepositoryProvider = Provider<AuthRepository>(
  (ref) => FakeAuthRepository(ref.watch(fakeBackendProvider)),
);
