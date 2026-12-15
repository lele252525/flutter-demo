import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';

/// ViewModel del profilo commerciante.
class MerchantProfileViewModel extends Notifier<void> {
  @override
  void build() {}

  /// Esce dall'account; il router riporta al benvenuto.
  Future<void> signOut() => ref.read(sessionProvider.notifier).end();
}

final merchantProfileViewModelProvider =
    NotifierProvider.autoDispose<MerchantProfileViewModel, void>(MerchantProfileViewModel.new);
