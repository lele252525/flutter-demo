import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/product_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Prodotti dal backend Spring Boot del negozio.
///
/// Il backend capisce di quale negozio si tratta dal token, quindi
/// `tenantId` qui non serve: resta nel contratto per i dati finti.
class HttpProductRepository implements ProductRepository {
  HttpProductRepository(this._api, this._session);

  final ApiClient _api;
  final Session? Function() _session;

  @override
  Future<List<Product>> getVisibleProducts(String tenantId) => _load('/api/products');

  @override
  Future<List<Product>> getAllProducts(String tenantId) => _load('/api/manage/products');

  Future<List<Product>> _load(String path) async {
    final session = _session();
    final baseUrl = session?.tenant.apiBaseUrl;
    if (session == null || baseUrl == null) {
      throw const ServerException(401, 'NO_SESSION');
    }
    final response = await _api.get(Uri.parse(baseUrl).resolve(path), token: session.accessToken);
    if (!response.isOk) {
      throw ServerException(response.statusCode, response.errorCode);
    }
    return [
      for (final json in response.jsonList) Product.fromJson(json as Map<String, dynamic>),
    ];
  }
}
