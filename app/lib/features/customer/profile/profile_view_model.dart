import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';

/// ViewModel del profilo cliente. Non ha stato proprio, solo azioni.
class CustomerProfileViewModel extends Notifier<void> {
  @override
  void build() {}

  /// Esce dal negozio attuale e torna al benvenuto (lo fa il router).
  Future<void> leaveStore() => ref.read(sessionProvider.notifier).end();
}

final customerProfileViewModelProvider =
    NotifierProvider.autoDispose<CustomerProfileViewModel, void>(CustomerProfileViewModel.new);
