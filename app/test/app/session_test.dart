import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:app_negozi/app/router.dart';
import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/auth_tokens.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/auth_repository.dart';
import 'package:app_negozi/data/repositories/tenant_repository.dart';
import 'package:app_negozi/data/services/session_store.dart';

/// Accesso automatico: l'app ricorda chi è entrato, rinnova i token da sola
/// e dopo 30 giorni chiede la password al commerciante.
void main() {
  const ottica = Tenant(
    id: 'otticarossi',
    code: 'OTTICAROSSI',
    name: 'Ottica Rossi',
    primaryColor: '#1E5AA8',
    apiBaseUrl: 'http://shop.test:8082',
  );

  late DateTime now;
  late MemorySessionStore store;
  late _AuthDiProva auth;
  late _NegoziDiProva negozi;

  setUp(() {
    now = DateTime(2026, 12, 15, 9);
    store = MemorySessionStore();
    auth = _AuthDiProva(() => now);
    negozi = _NegoziDiProva(() => now);
  });

  /// Un "telefono": ogni container è come un'apertura dell'app.
  ProviderContainer apriApp() {
    final container = ProviderContainer(overrides: [
      sessionStoreProvider.overrideWithValue(store),
      clockProvider.overrideWithValue(() => now),
      authRepositoryProvider.overrideWithValue(auth),
      tenantRepositoryProvider.overrideWithValue(negozi),
    ]);
    addTearDown(container.dispose);
    return container;
  }

  SignedIn titolare() => (
        tenant: ottica,
        role: UserRole.owner,
        tokens: AuthTokens(
          accessToken: 'token-1',
          accessExpiresAt: now.add(const Duration(hours: 8)),
          refreshToken: 'gettone',
          refreshExpiresAt: now.add(const Duration(days: 30)),
        ),
      );

  group('cliente', () {
    test('inserito il codice una volta, l\'app si riapre nel negozio', () async {
      final primaVolta = apriApp();
      await primaVolta.read(sessionProvider.notifier).start(await negozi.joinByCode('otticarossi'));

      // giorni dopo, l'app viene riaperta
      now = now.add(const Duration(days: 3));
      final riaperta = apriApp();
      await riaperta.read(sessionProvider.notifier).restore();

      expect(riaperta.read(sessionProvider)?.tenant.name, 'Ottica Rossi');
      expect(riaperta.read(sessionProvider)?.role, UserRole.customer);
    });

    test('token scaduto: si rinnova da solo con il codice adesione', () async {
      final app = apriApp();
      await app.read(sessionProvider.notifier).start(await negozi.joinByCode('otticarossi'));

      now = now.add(const Duration(days: 31)); // anche il token ospite è scaduto
      final token = await app.read(sessionProvider.notifier).validAccessToken();

      expect(negozi.codiciUsati, ['otticarossi', 'OTTICAROSSI']);
      expect(token, 'ospite-2');
      expect(app.read(sessionProvider), isNotNull);
    });

    test('negozio sospeso: si torna al benvenuto', () async {
      final app = apriApp();
      await app.read(sessionProvider.notifier).start(await negozi.joinByCode('otticarossi'));
      negozi.sospeso = true;
      now = now.add(const Duration(days: 31));

      await expectLater(
        app.read(sessionProvider.notifier).validAccessToken(),
        throwsA(isA<TenantNotFoundException>()),
      );
      expect(app.read(sessionProvider), isNull);
      expect(store.data, isNull);
    });
  });

  group('commerciante', () {
    test('entro i 30 giorni l\'app si riapre da sola', () async {
      await apriApp().read(sessionProvider.notifier).start(titolare(), email: 'Titolare@demo.it ');

      now = now.add(const Duration(days: 29));
      final riaperta = apriApp();
      await riaperta.read(sessionProvider.notifier).restore();

      expect(riaperta.read(sessionProvider)?.role, UserRole.owner);
      expect(riaperta.read(sessionProvider)?.email, 'titolare@demo.it');
    });

    test('dopo 8 ore il token si rinnova con il gettone, senza password', () async {
      final app = apriApp();
      await app.read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');

      now = now.add(const Duration(hours: 9));
      final token = await app.read(sessionProvider.notifier).validAccessToken();

      expect(token, 'token-rinnovato');
      expect(auth.rinnovi, 1);
      // il gettone e la sua scadenza restano quelli del login
      final saved = Session.fromJson(store.data!['session'] as Map<String, dynamic>);
      expect(saved.tokens!.refreshToken, 'gettone');
      expect(saved.tokens!.refreshExpiresAt, DateTime(2026, 12, 15, 9).add(const Duration(days: 30)));
    });

    test('più richieste insieme: un solo rinnovo', () async {
      final app = apriApp();
      await app.read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');
      now = now.add(const Duration(hours: 9));

      final controller = app.read(sessionProvider.notifier);
      await Future.wait([controller.validAccessToken(), controller.validAccessToken()]);

      expect(auth.rinnovi, 1);
    });

    test('dopo 30 giorni all\'apertura chiede la password, con email e negozio pronti', () async {
      await apriApp().read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');

      now = now.add(const Duration(days: 31));
      final riaperta = apriApp();
      await riaperta.read(sessionProvider.notifier).restore();

      expect(riaperta.read(sessionProvider), isNull);
      final reauth = riaperta.read(reauthProvider)!;
      expect(reauth.email, 'titolare@demo.it');
      expect(reauth.storeCode, 'OTTICAROSSI');
      expect(reauth.storeName, 'Ottica Rossi');
      // il router porta al login e ci resta
      expect(appRedirect(null, Routes.welcome, needsPassword: true), Routes.login);
      expect(appRedirect(null, Routes.manageCatalog, needsPassword: true), Routes.login);
      expect(appRedirect(null, Routes.login, needsPassword: true), isNull);
    });

    test('la richiesta di password resta anche chiudendo e riaprendo l\'app', () async {
      await apriApp().read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');
      now = now.add(const Duration(days: 31));
      await apriApp().read(sessionProvider.notifier).restore();

      final ancoraUnaVolta = apriApp();
      await ancoraUnaVolta.read(sessionProvider.notifier).restore();
      expect(ancoraUnaVolta.read(reauthProvider)?.email, 'titolare@demo.it');
    });

    test('accesso revocato dal portale: chiede la password', () async {
      final app = apriApp();
      await app.read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');
      auth.revocato = true;
      now = now.add(const Duration(hours: 9));

      await expectLater(
        app.read(sessionProvider.notifier).validAccessToken(),
        throwsA(isA<SessionExpiredException>()),
      );
      expect(app.read(sessionProvider), isNull);
      expect(app.read(reauthProvider)?.email, 'titolare@demo.it');
    });

    test('ridigitata la password, altri 30 giorni', () async {
      await apriApp().read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');
      now = now.add(const Duration(days: 31));
      final app = apriApp();
      await app.read(sessionProvider.notifier).restore();

      await app.read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');

      expect(app.read(reauthProvider), isNull);
      expect(app.read(sessionProvider)!.tokens!.refreshExpiresAt, now.add(const Duration(days: 30)));
    });

    test('Esci: il telefono dimentica tutto e avvisa il server', () async {
      final app = apriApp();
      await app.read(sessionProvider.notifier).start(titolare(), email: 'titolare@demo.it');

      await app.read(sessionProvider.notifier).end();

      expect(app.read(sessionProvider), isNull);
      expect(store.data, isNull);
      expect(auth.gettoniDisattivati, ['gettone']);
    });
  });

  test('dati salvati illeggibili: si riparte dal benvenuto senza errori', () async {
    store.data = {'session': {'formato': 'vecchio'}};
    final app = apriApp();
    await app.read(sessionProvider.notifier).restore();
    expect(app.read(sessionProvider), isNull);
    expect(store.data, isNull);
  });
}

class _AuthDiProva implements AuthRepository {
  _AuthDiProva(this._now);

  final DateTime Function() _now;
  int rinnovi = 0;
  bool revocato = false;
  final gettoniDisattivati = <String>[];

  @override
  Future<SignedIn> signInMerchant({required String email, required String password, String? storeCode}) =>
      throw UnimplementedError();

  @override
  Future<SignedIn> refresh(String refreshToken) async {
    if (revocato) throw const SessionExpiredException();
    rinnovi++;
    await Future<void>.delayed(Duration.zero);
    return (
      tenant: const Tenant(id: 'otticarossi', code: 'OTTICAROSSI', name: 'Ottica Rossi', primaryColor: '#1E5AA8'),
      role: UserRole.owner,
      tokens: AuthTokens(accessToken: 'token-rinnovato', accessExpiresAt: _now().add(const Duration(hours: 8))),
    );
  }

  @override
  Future<void> signOut(String refreshToken) async => gettoniDisattivati.add(refreshToken);
}

class _NegoziDiProva implements TenantRepository {
  _NegoziDiProva(this._now);

  final DateTime Function() _now;
  final codiciUsati = <String>[];
  bool sospeso = false;

  @override
  Future<SignedIn> joinByCode(String code) async {
    if (sospeso) throw TenantNotFoundException(code);
    codiciUsati.add(code);
    return (
      tenant: const Tenant(id: 'otticarossi', code: 'OTTICAROSSI', name: 'Ottica Rossi', primaryColor: '#1E5AA8'),
      role: UserRole.customer,
      tokens: AuthTokens(
        accessToken: 'ospite-${codiciUsati.length}',
        accessExpiresAt: _now().add(const Duration(days: 30)),
      ),
    );
  }
}
