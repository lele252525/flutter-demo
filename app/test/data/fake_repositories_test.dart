import 'package:flutter_test/flutter_test.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/fake/fake_auth_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_product_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_tenant_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

void main() {
  late FakeBackend backend;

  setUp(() => backend = FakeBackend());

  group('FakeTenantRepository', () {
    test('trova il negozio ignorando spazi e maiuscole', () async {
      final (:tenant, :role, accessToken: _) =
          await FakeTenantRepository(backend).joinByCode('  otticarossi ');
      expect(role, UserRole.customer);
      expect(tenant.name, 'Ottica Rossi');
      expect(tenant.primaryColor, '#1E5AA8');
      expect(tenant.modules, ['catalog', 'promotions']);
    });

    test('lancia TenantNotFoundException se il codice non esiste', () {
      expect(
        FakeTenantRepository(backend).joinByCode('PIZZERIA'),
        throwsA(isA<TenantNotFoundException>()),
      );
    });
  });

  group('FakeProductRepository', () {
    test('ai clienti mostra solo i prodotti visibili del negozio', () async {
      final products = await FakeProductRepository(backend).getVisibleProducts('t-ottica-rossi');
      expect(products.map((p) => p.id), ['p1', 'p2']);
    });

    test('al commerciante mostra anche i nascosti', () async {
      final products = await FakeProductRepository(backend).getAllProducts('t-ottica-rossi');
      expect(products.map((p) => p.id), ['p1', 'p2', 'p3']);
    });

    test('converte i prezzi interi del JSON in double', () async {
      final products = await FakeProductRepository(backend).getAllProducts('t-boutique-anna');
      expect(products.first.price, 120.0);
    });
  });

  group('FakeAuthRepository', () {
    test("un'email che inizia con staff entra come commesso", () async {
      final result = await FakeAuthRepository(backend)
          .signInMerchant(email: 'staff@demo.it', password: 'demo');
      expect(result.role, UserRole.staff);
    });

    test('rifiuta una password troppo corta', () {
      expect(
        FakeAuthRepository(backend).signInMerchant(email: 'titolare@demo.it', password: '12'),
        throwsA(isA<InvalidCredentialsException>()),
      );
    });
  });
}
