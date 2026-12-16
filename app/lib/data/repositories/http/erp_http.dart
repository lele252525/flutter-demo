import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/repositories/http/http_product_repository.dart' show BackendAccess;
import 'package:app_negozi/data/services/api_client.dart';

/// Chiamate al gestionale del backend (`/api/manage/erp`), comuni a magazzino e produzione
/// (≈ una classe base astratta condivisa da più DAO in Java).
///
/// - mette il token e, se il backend lo rifiuta (401), lo rinnova e riprova una volta;
/// - trasforma le risposte d'errore in eccezioni dell'app (422 = il gestionale spiega perché).
mixin ErpHttp {
  ApiClient get api;

  BackendAccess get access;

  static const base = '/api/manage/erp';

  /// Risposta d'errore → eccezione dell'app.
  ApiResponse ok(ApiResponse response) {
    if (response.isOk) return response;
    if (response.body case {'message': final String message} when response.statusCode == 422) {
      throw ValidationException(message);
    }
    throw ServerException(response.statusCode, response.errorCode);
  }

  Future<ApiResponse> request(String method, String path, {Map<String, String>? query, Object? body}) async {
    var response = await _send(method, path, query, body, forceRenew: false);
    if (response.statusCode == 401) {
      response = await _send(method, path, query, body, forceRenew: true);
    }
    return response;
  }

  Future<ApiResponse> _send(String method, String path, Map<String, String>? query, Object? body,
      {required bool forceRenew}) async {
    final credentials = await access(forceRenew: forceRenew);
    final baseUrl = credentials.baseUrl;
    if (baseUrl == null) throw const ServerException(401, 'NO_SESSION');
    var url = Uri.parse(baseUrl).resolve(path);
    if (query != null && query.isNotEmpty) url = url.replace(queryParameters: query);
    return method == 'POST'
        ? api.post(url, body ?? const {}, token: credentials.token)
        : api.get(url, token: credentials.token);
  }
}
