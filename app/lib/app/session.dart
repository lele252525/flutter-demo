import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/auth_tokens.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/auth_repository.dart';
import 'package:app_negozi/data/repositories/tenant_repository.dart';
import 'package:app_negozi/data/services/session_store.dart';

/// Chi è entrato e in quale negozio. Vale per tutta l'app
/// (≈ un bean con scope di sessione in Spring).
class Session {
  const Session({required this.tenant, required this.role, this.tokens, this.email});

  final Tenant tenant;
  final UserRole role;

  /// I token del microservizio (null con i dati finti).
  final AuthTokens? tokens;

  /// Email del commerciante: serve a riproporla quando l'accesso scade.
  final String? email;

  Map<String, dynamic> toJson() => {
        'tenant': tenant.toJson(),
        'role': role.name,
        'tokens': tokens?.toJson(),
        'email': email,
      };

  factory Session.fromJson(Map<String, dynamic> json) => Session(
        tenant: Tenant.fromJson(json['tenant'] as Map<String, dynamic>),
        role: UserRole.values.byName(json['role'] as String),
        tokens: switch (json['tokens']) {
          final Map<String, dynamic> tokens => AuthTokens.fromJson(tokens),
          _ => null,
        },
        email: json['email'] as String?,
      );
}

/// Il commerciante deve ridigitare la password (accesso scaduto).
class Reauth {
  const Reauth({required this.email, required this.storeCode, required this.storeName});

  final String email;
  final String storeCode;
  final String storeName;

  Map<String, dynamic> toJson() => {'email': email, 'store_code': storeCode, 'store_name': storeName};

  factory Reauth.fromJson(Map<String, dynamic> json) => Reauth(
        email: json['email'] as String,
        storeCode: json['store_code'] as String,
        storeName: json['store_name'] as String,
      );
}

/// Gestisce la sessione e la ricorda tra un'apertura e l'altra dell'app.
///
/// - Cliente: inserisce il codice adesione una volta; l'app si riapre sempre
///   nel negozio e rinnova da sola il token con quel codice.
/// - Commerciante: dopo email e password l'app si riapre da sola per 30 giorni
///   (il token da 8 ore si rinnova con il gettone di rinnovo). Poi chiede di
///   nuovo la password e riparte per altri 30 giorni.
///
/// Il router e il tema osservano la sessione: quando cambia, l'app cambia
/// schermata e colori da sola.
class SessionController extends Notifier<Session?> {
  Future<AuthTokens?>? _renewing;

  @override
  Session? build() => null;

  SessionStore get _store => ref.read(sessionStoreProvider);

  DateTime _now() => ref.read(clockProvider)();

  /// All'avvio: riapre il negozio salvato, oppure prepara la richiesta
  /// della password se l'accesso del commerciante è scaduto.
  Future<void> restore() async {
    final saved = await _store.read();
    if (saved == null) return;
    try {
      if (saved['reauth'] case final Map<String, dynamic> reauth) {
        ref.read(reauthProvider.notifier).set(Reauth.fromJson(reauth));
        return;
      }
      final session = Session.fromJson(saved['session'] as Map<String, dynamic>);
      if (session.role.isMerchant && (session.tokens?.refreshExpiredAt(_now()) ?? false)) {
        await _expire(session);
        return;
      }
      state = session;
    } catch (_) {
      await _store.clear(); // dati salvati di una versione vecchia: si rientra
    }
  }

  /// Dopo un accesso riuscito.
  Future<void> start(SignedIn signedIn, {String? email}) async {
    ref.read(reauthProvider.notifier).set(null);
    final session = Session(
      tenant: signedIn.tenant,
      role: signedIn.role,
      tokens: signedIn.tokens,
      email: email?.trim().toLowerCase(),
    );
    state = session;
    await _store.write({'session': session.toJson()});
  }

  /// Un token valido per chiamare il backend, rinnovato se serve.
  /// [force]: rinnova anche se sembra valido (il backend l'ha rifiutato).
  Future<String?> validAccessToken({bool force = false}) async {
    final tokens = state?.tokens;
    if (tokens == null) return null;
    if (!force && tokens.accessValidAt(_now())) return tokens.accessToken;
    // Se più schermate chiedono il token insieme, il rinnovo si fa una volta sola.
    _renewing ??= _renew().whenComplete(() => _renewing = null);
    return (await _renewing)?.accessToken;
  }

  Future<AuthTokens?> _renew() async {
    final current = state;
    final tokens = current?.tokens;
    if (current == null || tokens == null) return null;

    if (current.role.isMerchant) {
      final refreshToken = tokens.refreshToken;
      if (refreshToken == null || tokens.refreshExpiredAt(_now())) {
        await _expire(current);
        throw const SessionExpiredException();
      }
      try {
        final renewed = await ref.read(authRepositoryProvider).refresh(refreshToken);
        return await _apply(current, renewed);
      } on SessionExpiredException {
        await _expire(current);
        rethrow;
      }
    }

    // Cliente: si rientra con il codice adesione, senza chiedere nulla.
    try {
      final renewed = await ref.read(tenantRepositoryProvider).joinByCode(current.tenant.code);
      return await _apply(current, renewed);
    } on TenantNotFoundException {
      await end(); // il negozio non esiste più o è sospeso: si torna all'inizio
      rethrow;
    }
  }

  Future<AuthTokens?> _apply(Session current, SignedIn renewed) async {
    final tokens = renewed.tokens?.keepRefreshFrom(current.tokens!);
    final session = Session(
      tenant: renewed.tenant, // nome, colore o moduli cambiati dal portale arrivano qui
      role: renewed.role,
      tokens: tokens,
      email: current.email,
    );
    state = session;
    await _store.write({'session': session.toJson()});
    return tokens;
  }

  /// Accesso del commerciante scaduto: si torna al login con l'email pronta.
  Future<void> _expire(Session session) async {
    final reauth = Reauth(
      email: session.email ?? '',
      storeCode: session.tenant.code,
      storeName: session.tenant.name,
    );
    state = null;
    ref.read(reauthProvider.notifier).set(reauth);
    await _store.write({'reauth': reauth.toJson()});
  }

  /// "Esci" (commerciante) o "Cambia negozio" (cliente): si dimentica tutto.
  Future<void> end() async {
    final refreshToken = state?.tokens?.refreshToken;
    state = null;
    ref.read(reauthProvider.notifier).set(null);
    await _store.clear();
    if (refreshToken != null) {
      // Il server smette di accettare il gettone; se non risponde pazienza:
      // dal telefono è già cancellato.
      unawaited(ref.read(authRepositoryProvider).signOut(refreshToken).catchError((_) {}));
    }
  }
}

final sessionProvider = NotifierProvider<SessionController, Session?>(SessionController.new);

/// Presente quando il commerciante deve ridigitare la password.
class ReauthController extends Notifier<Reauth?> {
  @override
  Reauth? build() => null;

  void set(Reauth? value) => state = value;
}

final reauthProvider = NotifierProvider<ReauthController, Reauth?>(ReauthController.new);
