import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/user_role.dart';
import 'package:app_negozi/data/repositories/http/http_auth_repository.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart';
import 'package:app_negozi/data/repositories/http/http_tenant_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Test dei repository HTTP con un server finto (MockClient): si controlla
/// cosa l'app manda e come interpreta le risposte, senza avviare i server veri.
/// Le risposte hanno la stessa forma JSON del microservizio e del backend.
void main() {
  const authUrl = 'http://auth.test:8081';

  final ottica = {
    'slug': 'otticarossi',
    'name': 'Ottica Rossi',
    'primary_color': '#1E5AA8',
    'modules': ['catalog', 'promotions'],
    'api_base_url': 'http://shop.test:8082',
  };

  http.Response jsonResponse(Object body, [int status = 200]) => http.Response(
        jsonEncode(body),
        status,
        headers: {'content-type': 'application/json'},
      );

  ApiClient apiReplying(Future<http.Response> Function(http.Request request) handler) =>
      ApiClient(MockClient(handler));

  group('HttpTenantRepository (codice negozio)', () {
    test('manda il codice e restituisce negozio, ruolo cliente e token', () async {
      late http.Request sent;
      final repository = HttpTenantRepository(
        apiReplying((request) async {
          sent = request;
          return jsonResponse({
            'tenant_selection_required': false,
            'access_token': 'token-cliente',
            'token_type': 'Bearer',
            'expires_in': 2592000,
            'role': 'CUSTOMER',
            'tenant': ottica,
          });
        }),
        authUrl: authUrl,
      );

      final result = await repository.joinByCode('  otticarossi ');

      expect(sent.method, 'POST');
      expect(sent.url.toString(), '$authUrl/api/auth/guest');
      expect(jsonDecode(sent.body), {'slug': 'OTTICAROSSI'});
      expect(result.role, UserRole.customer);
      expect(result.tokens!.accessToken, 'token-cliente');
      expect(result.tokens!.refreshToken, isNull); // il cliente non ha gettone di rinnovo
      expect(result.tenant.code, 'OTTICAROSSI');
      expect(result.tenant.name, 'Ottica Rossi');
      expect(result.tenant.primaryColor, '#1E5AA8');
      expect(result.tenant.modules, ['catalog', 'promotions']);
      expect(result.tenant.apiBaseUrl, 'http://shop.test:8082');
    });

    test('404 diventa TenantNotFoundException', () {
      final repository = HttpTenantRepository(
        apiReplying((_) async => jsonResponse({'code': 'TENANT_NOT_FOUND', 'message': '...'}, 404)),
        authUrl: authUrl,
      );
      expect(repository.joinByCode('pizzeria'), throwsA(isA<TenantNotFoundException>()));
    });

    test('server spento o rete assente diventa NetworkException', () {
      final repository = HttpTenantRepository(
        apiReplying((_) async => throw http.ClientException('Connection refused')),
        authUrl: authUrl,
      );
      expect(repository.joinByCode('otticarossi'), throwsA(isA<NetworkException>()));
    });

    test('errore 500 diventa ServerException', () {
      final repository = HttpTenantRepository(
        apiReplying((_) async => http.Response('<html>errore</html>', 500)),
        authUrl: authUrl,
      );
      expect(repository.joinByCode('otticarossi'), throwsA(isA<ServerException>()));
    });
  });

  group('HttpAuthRepository (login commercianti)', () {
    test('login riuscito: ruolo titolare e token', () async {
      late Map<String, dynamic> body;
      final repository = HttpAuthRepository(
        apiReplying((request) async {
          body = jsonDecode(request.body) as Map<String, dynamic>;
          return jsonResponse({
            'tenant_selection_required': false,
            'access_token': 'token-titolare',
            'expires_in': 28800,
            'refresh_token': 'gettone-30-giorni',
            'refresh_expires_in': 2592000,
            'role': 'OWNER',
            'tenant': ottica,
          });
        }),
        authUrl: authUrl,
      );

      final result = await repository.signInMerchant(email: ' titolare@demo.it ', password: 'demo1234');

      expect(body, {'email': 'titolare@demo.it', 'password': 'demo1234'});
      expect(result.role, UserRole.owner);
      expect(result.tokens!.accessToken, 'token-titolare');
      expect(result.tokens!.refreshToken, 'gettone-30-giorni');
      expect(
        result.tokens!.refreshExpiresAt!.difference(DateTime.now()).inDays,
        inInclusiveRange(29, 30),
      );
    });

    test('chi lavora in più negozi riceve l\'elenco da cui scegliere', () async {
      final repository = HttpAuthRepository(
        apiReplying((_) async => jsonResponse({
              'tenant_selection_required': true,
              'tenants': [
                ottica,
                {...ottica, 'slug': 'boutiqueanna', 'name': 'Boutique Anna'},
              ],
            })),
        authUrl: authUrl,
      );

      await expectLater(
        repository.signInMerchant(email: 'multi@demo.it', password: 'demo1234'),
        throwsA(isA<TenantSelectionRequiredException>().having(
          (e) => e.stores,
          'stores',
          [(code: 'OTTICAROSSI', name: 'Ottica Rossi'), (code: 'BOUTIQUEANNA', name: 'Boutique Anna')],
        )),
      );
    });

    test('con il negozio scelto manda tenant_slug in minuscolo', () async {
      late Map<String, dynamic> body;
      final repository = HttpAuthRepository(
        apiReplying((request) async {
          body = jsonDecode(request.body) as Map<String, dynamic>;
          return jsonResponse({'access_token': 't', 'role': 'STAFF', 'tenant': ottica});
        }),
        authUrl: authUrl,
      );

      final result = await repository.signInMerchant(
        email: 'multi@demo.it',
        password: 'demo1234',
        storeCode: 'BOUTIQUEANNA',
      );

      expect(body['tenant_slug'], 'boutiqueanna');
      expect(result.role, UserRole.staff);
    });

    test('401 diventa InvalidCredentialsException', () {
      final repository = HttpAuthRepository(
        apiReplying((_) async => jsonResponse({'code': 'INVALID_CREDENTIALS'}, 401)),
        authUrl: authUrl,
      );
      expect(
        repository.signInMerchant(email: 'titolare@demo.it', password: 'sbagliata'),
        throwsA(isA<InvalidCredentialsException>()),
      );
    });
  });

  group('HttpAuthRepository (accesso automatico)', () {
    test('rinnovo: nuovo token, il gettone non torna indietro', () async {
      late http.Request sent;
      final repository = HttpAuthRepository(
        apiReplying((request) async {
          sent = request;
          return jsonResponse({
            'access_token': 'token-nuovo',
            'expires_in': 28800,
            'refresh_expires_in': 86400,
            'role': 'OWNER',
            'tenant': ottica,
          });
        }),
        authUrl: authUrl,
      );

      final result = await repository.refresh('gettone');

      expect(sent.url.path, '/api/auth/refresh');
      expect(jsonDecode(sent.body), {'refresh_token': 'gettone'});
      expect(result.tokens!.accessToken, 'token-nuovo');
      expect(result.tokens!.refreshToken, isNull);
    });

    test('gettone scaduto o revocato: SessionExpiredException', () {
      final repository = HttpAuthRepository(
        apiReplying((_) async => jsonResponse({'code': 'SESSION_EXPIRED'}, 401)),
        authUrl: authUrl,
      );
      expect(repository.refresh('vecchio'), throwsA(isA<SessionExpiredException>()));
    });

    test('uscita: avvisa il server', () async {
      late Uri url;
      final repository = HttpAuthRepository(
        apiReplying((request) async {
          url = request.url;
          return http.Response('', 204);
        }),
        authUrl: authUrl,
      );
      await repository.signOut('gettone');
      expect(url.path, '/api/auth/logout');
    });
  });

  group('HttpProductRepository (backend del negozio)', () {
    Future<({String? baseUrl, String? token})> access({bool forceRenew = false}) async =>
        (baseUrl: 'http://shop.test:8082', token: forceRenew ? 'token-rinnovato' : 'token-cliente');

    test('chiede i prodotti al backend del negozio con il token', () async {
      late http.Request sent;
      final repository = HttpProductRepository(
        apiReplying((request) async {
          sent = request;
          return jsonResponse([
            {
              'id': 'a1',
              'tenant_id': 'b2',
              'category_id': null,
              'sku': 'OCC-01',
              'name': {'it': 'Occhiali da sole', 'en': 'Sunglasses'},
              'description': {'it': 'Lenti polarizzate'},
              'price': 89.00,
              'visible': true,
              'image_url': null,
            },
          ]);
        }),
        access,
      );

      final products = await repository.getVisibleProducts('ignorato');

      expect(sent.url.toString(), 'http://shop.test:8082/api/products');
      expect(sent.headers['Authorization'], 'Bearer token-cliente');
      expect(products.single.name['it'], 'Occhiali da sole');
      expect(products.single.price, 89.0);
    });

    test('il catalogo di gestione usa /api/manage/products', () async {
      late Uri url;
      final repository = HttpProductRepository(
        apiReplying((request) async {
          url = request.url;
          return jsonResponse(<Object>[]);
        }),
        access,
      );

      expect(await repository.getAllProducts('ignorato'), isEmpty);
      expect(url.path, '/api/manage/products');
    });

    test('token rifiutato: rinnova e riprova una volta', () async {
      final tokensUsed = <String?>[];
      final repository = HttpProductRepository(
        apiReplying((request) async {
          tokensUsed.add(request.headers['Authorization']);
          return tokensUsed.length == 1
              ? jsonResponse({'code': 'UNAUTHORIZED'}, 401)
              : jsonResponse(<Object>[]);
        }),
        access,
      );

      expect(await repository.getVisibleProducts('ignorato'), isEmpty);
      expect(tokensUsed, ['Bearer token-cliente', 'Bearer token-rinnovato']);
    });

    test('se anche il token rinnovato viene rifiutato: ServerException 401', () {
      final repository = HttpProductRepository(
        apiReplying((_) async => jsonResponse({'code': 'UNAUTHORIZED'}, 401)),
        access,
      );
      expect(
        repository.getVisibleProducts('ignorato'),
        throwsA(isA<ServerException>().having((e) => e.statusCode, 'statusCode', 401)),
      );
    });
  });
}
