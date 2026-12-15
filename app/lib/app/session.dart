import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Chi è entrato e in quale negozio. Vale per tutta l'app
/// (≈ un bean con scope di sessione in Spring).
class Session {
  const Session({required this.tenant, required this.role, this.accessToken});

  final Tenant tenant;
  final UserRole role;

  /// Token JWT rilasciato dal microservizio; va in ogni richiesta al backend.
  /// Per ora resta solo in memoria: chiudendo l'app si rientra.
  final String? accessToken;
}

/// Gestisce la sessione. Il router e il tema la osservano: quando cambia,
/// l'app cambia schermata e colori da sola.
class SessionController extends Notifier<Session?> {
  @override
  Session? build() => null; // all'avvio nessuno è entrato

  void start(SignedIn signedIn) {
    state = Session(
      tenant: signedIn.tenant,
      role: signedIn.role,
      accessToken: signedIn.accessToken,
    );
  }

  void end() {
    state = null;
  }
}

final sessionProvider = NotifierProvider<SessionController, Session?>(
  SessionController.new,
);
