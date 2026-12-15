/// I "pass" rilasciati dal microservizio.
///
/// - [accessToken]: va al backend in ogni richiesta; dura poco (8 ore per i
///   commercianti, 30 giorni per i clienti) e l'app lo rinnova da sola.
/// - [refreshToken]: solo per i commercianti, è il gettone di rinnovo. Vale
///   fino a [refreshExpiresAt] (30 giorni dall'ultimo login con password);
///   dopo serve di nuovo la password.
class AuthTokens {
  const AuthTokens({
    required this.accessToken,
    required this.accessExpiresAt,
    this.refreshToken,
    this.refreshExpiresAt,
  });

  final String accessToken;
  final DateTime accessExpiresAt;
  final String? refreshToken;
  final DateTime? refreshExpiresAt;

  /// Il token è ancora buono per almeno un minuto?
  bool accessValidAt(DateTime now) => accessExpiresAt.isAfter(now.add(const Duration(minutes: 1)));

  /// I 30 giorni dell'accesso automatico sono finiti?
  bool refreshExpiredAt(DateTime now) => refreshExpiresAt != null && !refreshExpiresAt!.isAfter(now);

  /// Dopo un rinnovo il server non rimanda il gettone: si tiene quello di prima.
  AuthTokens keepRefreshFrom(AuthTokens previous) => AuthTokens(
        accessToken: accessToken,
        accessExpiresAt: accessExpiresAt,
        refreshToken: refreshToken ?? previous.refreshToken,
        refreshExpiresAt: refreshExpiresAt ?? previous.refreshExpiresAt,
      );

  Map<String, dynamic> toJson() => {
        'access_token': accessToken,
        'access_expires_at': accessExpiresAt.toIso8601String(),
        'refresh_token': refreshToken,
        'refresh_expires_at': refreshExpiresAt?.toIso8601String(),
      };

  factory AuthTokens.fromJson(Map<String, dynamic> json) => AuthTokens(
        accessToken: json['access_token'] as String,
        accessExpiresAt: DateTime.parse(json['access_expires_at'] as String),
        refreshToken: json['refresh_token'] as String?,
        refreshExpiresAt: switch (json['refresh_expires_at']) {
          final String value => DateTime.parse(value),
          _ => null,
        },
      );
}
