/// Configurazione scelta al momento della compilazione con `--dart-define`
/// (≈ le proprietà di `application.properties`, ma fissate dentro l'app).
///
/// Esempi:
/// ```
/// flutter run                                              # dati finti, nessun server
/// flutter run --dart-define=AUTH_URL=http://10.0.2.2:8081  # emulatore Android + server sul PC
/// flutter build apk --debug --dart-define=AUTH_URL=http://192.168.1.10:8081 \
///                           --dart-define=BACKEND_URL=http://192.168.1.10:8082  # telefono vero
/// ```
abstract final class AppConfig {
  /// Indirizzo del microservizio di autenticazione. Vuoto = dati finti.
  static const authUrl = String.fromEnvironment('AUTH_URL');

  /// Solo per le prove: usa questo backend al posto di quello indicato dal
  /// negozio (in sviluppo i negozi indicano 10.0.2.2, che esiste solo
  /// nell'emulatore). Vuoto = quello del negozio.
  static const backendUrl = String.fromEnvironment('BACKEND_URL');

  /// true se l'app parla con i server veri.
  static bool get useRealServers => authUrl.isNotEmpty;
}
