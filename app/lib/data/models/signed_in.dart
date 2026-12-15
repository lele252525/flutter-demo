import 'package:app_negozi/data/models/auth_tokens.dart';
import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Risultato di un accesso riuscito (cliente con codice adesione o
/// commerciante con email e password): il negozio, il ruolo e i token.
/// I token sono null con i dati finti.
typedef SignedIn = ({Tenant tenant, UserRole role, AuthTokens? tokens});
