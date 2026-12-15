import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/repositories/http/auth_json.dart';
import 'package:app_negozi/data/repositories/tenant_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Il cliente entra con il codice del negozio: `POST /api/auth/guest`.
class HttpTenantRepository implements TenantRepository {
  HttpTenantRepository(this._api, {required String authUrl}) : _authUrl = Uri.parse(authUrl);

  final ApiClient _api;
  final Uri _authUrl;

  @override
  Future<SignedIn> joinByCode(String code) async {
    final normalized = code.trim().toUpperCase();
    final response = await _api.post(_authUrl.resolve('/api/auth/guest'), {'slug': normalized});
    return switch (response.statusCode) {
      200 => AuthJson.signedIn(response.json),
      // 404: codice inesistente o negozio sospeso; 400: codice vuoto o non valido
      404 || 400 => throw TenantNotFoundException(normalized),
      _ => throw ServerException(response.statusCode, response.errorCode),
    };
  }
}
