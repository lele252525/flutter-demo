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

/// L'utente lavora in più negozi: deve scegliere in quale entrare
/// e ripetere il login indicando il codice.
class TenantSelectionRequiredException extends AppException {
  const TenantSelectionRequiredException(this.stores);

  final List<({String code, String name})> stores;

  @override
  String toString() => 'TenantSelectionRequiredException(${stores.length})';
}

/// Il server non risponde: niente rete, indirizzo sbagliato, server spento.
class NetworkException extends AppException {
  const NetworkException();

  @override
  String toString() => 'NetworkException';
}

/// Il server ha risposto con un errore inatteso (es. 500).
class ServerException extends AppException {
  const ServerException(this.statusCode, [this.code]);

  final int statusCode;
  final String? code;

  @override
  String toString() => 'ServerException($statusCode, $code)';
}

/// L'accesso automatico del commerciante non vale più: sono passati 30 giorni,
/// oppure dal portale è stato tolto dallo staff, disattivato o gli è stata
/// cambiata la password. Serve di nuovo la password.
class SessionExpiredException extends AppException {
  const SessionExpiredException();

  @override
  String toString() => 'SessionExpiredException';
}

/// Il gestionale ha rifiutato l'operazione e spiega perché
/// (es. "Servono altre 3 unità di …"): il messaggio si mostra così com'è.
class ValidationException extends AppException {
  const ValidationException(this.message);

  final String message;

  @override
  String toString() => 'ValidationException($message)';
}
