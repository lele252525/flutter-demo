import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/repositories/fake/fake_auth_repository.dart';
import 'package:app_negozi/data/repositories/http/http_auth_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

/// Contratto per l'accesso di titolari e commessi.
abstract interface class AuthRepository {
  /// Lancia InvalidCredentialsException se le credenziali non sono valide e
  /// TenantSelectionRequiredException se l'utente lavora in più negozi e
  /// [storeCode] non è indicato.
  Future<SignedIn> signInMerchant({
    required String email,
    required String password,
    String? storeCode,
  });

  /// Nuovo token con il gettone di rinnovo, senza password.
  /// Lancia SessionExpiredException se l'accesso automatico non vale più.
  Future<SignedIn> refresh(String refreshToken);

  /// "Esci": il gettone di questo telefono smette di valere sul server.
  Future<void> signOut(String refreshToken);
}

final authRepositoryProvider = Provider<AuthRepository>(
  (ref) => AppConfig.useRealServers
      ? HttpAuthRepository(ref.watch(apiClientProvider), authUrl: AppConfig.authUrl)
      : FakeAuthRepository(ref.watch(fakeBackendProvider)),
);
