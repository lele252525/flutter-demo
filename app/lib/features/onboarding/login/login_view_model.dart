import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/data/repositories/auth_repository.dart';

/// ViewModel del login di titolari e commessi.
class LoginViewModel extends Notifier<AsyncValue<void>> {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  /// [storeCode] serve solo a chi lavora in più negozi: la prima volta il
  /// server risponde con l'elenco (TenantSelectionRequiredException), poi
  /// l'utente ne sceglie uno e si ripete il login.
  Future<void> signIn({required String email, required String password, String? storeCode}) async {
    state = const AsyncLoading();
    try {
      final signedIn = await ref
          .read(authRepositoryProvider)
          .signInMerchant(email: email, password: password, storeCode: storeCode);
      await ref.read(sessionProvider.notifier).start(signedIn, email: email);
      if (ref.mounted) state = const AsyncData(null);
    } catch (error, stackTrace) {
      if (ref.mounted) state = AsyncError(error, stackTrace);
    }
  }

  /// Dalla richiesta di password: rinuncia e torna alla schermata iniziale.
  void backToStart() => ref.read(sessionProvider.notifier).end();
}

final loginViewModelProvider =
    NotifierProvider.autoDispose<LoginViewModel, AsyncValue<void>>(LoginViewModel.new);
