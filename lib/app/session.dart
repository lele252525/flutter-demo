import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Chi è entrato e in quale negozio. Vale per tutta l'app
/// (≈ un bean con scope di sessione in Spring).
class Session {
  const Session({required this.tenant, required this.role});

  final Tenant tenant;
  final UserRole role;
}

/// Gestisce la sessione. Il router e il tema la osservano: quando cambia,
/// l'app cambia schermata e colori da sola.
class SessionController extends Notifier<Session?> {
  @override
  Session? build() => null; // all'avvio nessuno è entrato

  void start(Tenant tenant, UserRole role) {
    state = Session(tenant: tenant, role: role);
  }

  void end() {
    state = null;
  }
}

final sessionProvider = NotifierProvider<SessionController, Session?>(
  SessionController.new,
);
