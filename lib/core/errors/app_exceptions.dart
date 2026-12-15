/// Eccezioni dell'app. Essendo "sealed", uno switch può gestirle tutte
/// e il compilatore avvisa se se ne dimentica una.
sealed class AppException implements Exception {
  const AppException();
}

/// Nessun negozio con il codice inserito.
class TenantNotFoundException extends AppException {
  const TenantNotFoundException(this.code);

  final String code;

  @override
  String toString() => 'TenantNotFoundException($code)';
}

/// Email o password non valide.
class InvalidCredentialsException extends AppException {
  const InvalidCredentialsException();

  @override
  String toString() => 'InvalidCredentialsException';
}
