import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/repositories/auth_repository.dart';
import 'package:app_negozi/data/repositories/http/auth_json.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Login di titolari e commessi: `POST /api/auth/login`.
class HttpAuthRepository implements AuthRepository {
  HttpAuthRepository(this._api, {required String authUrl}) : _authUrl = Uri.parse(authUrl);

  final ApiClient _api;
  final Uri _authUrl;

  @override
  Future<SignedIn> signInMerchant({
    required String email,
    required String password,
    String? storeCode,
  }) async {
    final response = await _api.post(_authUrl.resolve('/api/auth/login'), {
      'email': email.trim(),
      'password': password,
      if (storeCode != null) 'tenant_slug': storeCode.toLowerCase(),
    });
    return switch (response.statusCode) {
      200 => AuthJson.signedIn(response.json),
      // 401: credenziali sbagliate; 400: email scritta male o campo vuoto;
      // 403: l'utente non lavora nel negozio scelto
      401 || 400 || 403 => throw const InvalidCredentialsException(),
      _ => throw ServerException(response.statusCode, response.errorCode),
    };
  }

  @override
  Future<SignedIn> refresh(String refreshToken) async {
    final response = await _api.post(_authUrl.resolve('/api/auth/refresh'), {'refresh_token': refreshToken});
    return switch (response.statusCode) {
      200 => AuthJson.signedIn(response.json),
      401 || 400 => throw const SessionExpiredException(),
      _ => throw ServerException(response.statusCode, response.errorCode),
    };
  }

  @override
  Future<void> signOut(String refreshToken) async {
    await _api.post(_authUrl.resolve('/api/auth/logout'), {'refresh_token': refreshToken});
  }
}
