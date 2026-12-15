import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/data/models/auth_tokens.dart';
import 'package:app_negozi/data/models/signed_in.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Conversioni dal JSON del microservizio ai modelli dell'app.
/// Il microservizio chiama il negozio "slug" (otticarossi); l'app lo mostra
/// come codice in maiuscolo (OTTICAROSSI).
abstract final class AuthJson {
  /// `{"slug":..., "name":..., "primary_color":..., "modules":[...], "api_base_url":...}`
  static Tenant tenant(Map<String, dynamic> json) {
    final slug = json['slug'] as String;
    return Tenant(
      id: slug,
      code: slug.toUpperCase(),
      name: json['name'] as String,
      primaryColor: json['primary_color'] as String,
      modules: [for (final m in json['modules'] as List? ?? const []) m as String],
      apiBaseUrl: AppConfig.backendUrl.isNotEmpty
          ? AppConfig.backendUrl
          : json['api_base_url'] as String?,
    );
  }

  /// Risposta di `/api/auth/guest` e `/api/auth/login`.
  static SignedIn signedIn(Map<String, dynamic> json) {
    if (json['tenant_selection_required'] == true) {
      throw TenantSelectionRequiredException([
        for (final t in json['tenants'] as List)
          (
            code: (t['slug'] as String).toUpperCase(),
            name: t['name'] as String,
          ),
      ]);
    }
    final now = DateTime.now();
    final refreshExpiresIn = json['refresh_expires_in'] as int?;
    return (
      tenant: tenant(json['tenant'] as Map<String, dynamic>),
      role: role(json['role'] as String),
      tokens: AuthTokens(
        accessToken: json['access_token'] as String,
        accessExpiresAt: now.add(Duration(seconds: json['expires_in'] as int? ?? 0)),
        refreshToken: json['refresh_token'] as String?,
        refreshExpiresAt: refreshExpiresIn == null ? null : now.add(Duration(seconds: refreshExpiresIn)),
      ),
    );
  }

  /// "OWNER" → UserRole.owner
  static UserRole role(String value) => switch (value) {
        'OWNER' => UserRole.owner,
        'STAFF' => UserRole.staff,
        'CUSTOMER' => UserRole.customer,
        _ => throw ServerException(200, 'UNKNOWN_ROLE'),
      };
}
