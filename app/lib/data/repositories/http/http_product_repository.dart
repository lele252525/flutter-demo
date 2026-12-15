import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/product_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Indirizzo del backend del negozio e token valido (rinnovato se serve).
typedef BackendAccess = Future<({String? baseUrl, String? token})> Function({bool forceRenew});

/// Prodotti dal backend Spring Boot del negozio.
///
/// Il backend capisce di quale negozio si tratta dal token, quindi
/// `tenantId` qui non serve: resta nel contratto per i dati finti.
class HttpProductRepository implements ProductRepository {
  HttpProductRepository(this._api, this._access);

  final ApiClient _api;
  final BackendAccess _access;

  @override
  Future<List<Product>> getVisibleProducts(String tenantId) => _load('/api/products');

  @override
  Future<List<Product>> getAllProducts(String tenantId) => _load('/api/manage/products');

  Future<List<Product>> _load(String path) async {
    var response = await _get(path, forceRenew: false);
    if (response.statusCode == 401) {
      // Token rifiutato prima della scadenza prevista: si rinnova e si riprova una volta.
      response = await _get(path, forceRenew: true);
    }
    if (!response.isOk) {
      throw ServerException(response.statusCode, response.errorCode);
    }
    return [
      for (final json in response.jsonList) Product.fromJson(json as Map<String, dynamic>),
    ];
  }

  Future<ApiResponse> _get(String path, {required bool forceRenew}) async {
    final access = await _access(forceRenew: forceRenew);
    final baseUrl = access.baseUrl;
    if (baseUrl == null) {
      throw const ServerException(401, 'NO_SESSION');
    }
    return _api.get(Uri.parse(baseUrl).resolve(path), token: access.token);
  }
}
