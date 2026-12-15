import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/tenant_repository.dart';

/// ViewModel della schermata di benvenuto.
/// Lo stato è un `AsyncValue<void>`: "pronto", "in caricamento" oppure "errore".
class WelcomeViewModel extends Notifier<AsyncValue<void>> {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  /// Il cliente inserisce il codice del negozio ed entra come cliente.
  Future<void> joinStore(String code) async {
    if (code.trim().isEmpty) return;
    state = const AsyncLoading();
    try {
      final tenant = await ref.read(tenantRepositoryProvider).joinByCode(code);
      // Non serve navigare a mano: il router vede la nuova sessione e
      // porta l'utente nell'area cliente.
      ref.read(sessionProvider.notifier).start(tenant, UserRole.customer);
      if (ref.mounted) state = const AsyncData(null);
    } catch (error, stackTrace) {
      if (ref.mounted) state = AsyncError(error, stackTrace);
    }
  }
}

final welcomeViewModelProvider =
    NotifierProvider.autoDispose<WelcomeViewModel, AsyncValue<void>>(WelcomeViewModel.new);
