import 'package:flutter_test/flutter_test.dart';

import 'package:app_negozi/app/router.dart';
import 'package:app_negozi/app/routes.dart';
import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/features/merchant/shell/merchant_shell.dart';

/// Regole di accesso alle schermate in base al ruolo (≈ test JUnit).
void main() {
  const tenant = Tenant(id: 't1', code: 'TEST', name: 'Test', primaryColor: '#000000');
  Session sessionAs(UserRole role) => Session(tenant: tenant, role: role);

  group('senza sessione', () {
    test('può stare nel benvenuto e nel login', () {
      expect(appRedirect(null, Routes.welcome), isNull);
      expect(appRedirect(null, Routes.login), isNull);
    });

    test('viene rimandato al benvenuto dalle aree riservate', () {
      expect(appRedirect(null, Routes.shopCatalog), Routes.welcome);
      expect(appRedirect(null, Routes.manageCatalog), Routes.welcome);
    });
  });

  group('cliente', () {
    final session = sessionAs(UserRole.customer);

    test('non può aprire il magazzino', () {
      expect(appRedirect(session, Routes.manageStock), Routes.shopCatalog);
    });

    test('dal benvenuto va alla vetrina', () {
      expect(appRedirect(session, Routes.welcome), Routes.shopCatalog);
    });

    test("non può aprire l'area commerciante", () {
      expect(appRedirect(session, Routes.manageCatalog), Routes.shopCatalog);
      expect(appRedirect(session, Routes.manageStore), Routes.shopCatalog);
    });
  });

  group('commesso', () {
    final session = sessionAs(UserRole.staff);

    test('dal login va al catalogo di gestione', () {
      expect(appRedirect(session, Routes.login), Routes.manageCatalog);
    });

    test('non può aprire impostazioni negozio e staff', () {
      expect(appRedirect(session, Routes.manageStore), Routes.manageCatalog);
      expect(appRedirect(session, Routes.manageStaff), Routes.manageCatalog);
    });

    test("può aprire l'anteprima cliente", () {
      expect(appRedirect(session, Routes.shopCatalog), isNull);
    });

    test('può aprire magazzino, scheda articolo e carico', () {
      expect(appRedirect(session, Routes.manageStock), isNull);
      expect(appRedirect(session, Routes.stockItem('OCC-SOLE-01')), isNull);
      expect(appRedirect(session, Routes.manageReceipt), isNull);
    });

    test('nel menu il magazzino viene subito dopo il catalogo', () {
      // negozio di prova senza promozioni: catalogo, magazzino, (negozio), profilo
      expect(merchantBranches(session), [0, 4, 3]);
      expect(merchantBranches(sessionAs(UserRole.owner)), [0, 4, 2, 3]);
    });
  });

  group('titolare', () {
    final session = sessionAs(UserRole.owner);

    test('può aprire impostazioni negozio e staff', () {
      expect(appRedirect(session, Routes.manageStore), isNull);
      expect(appRedirect(session, Routes.manageStaff), isNull);
    });
  });
}
