import 'package:app_negozi/data/models/tenant.dart';
import 'package:app_negozi/data/models/user_role.dart';

/// Risultato di un accesso riuscito (cliente con codice o commerciante con
/// email e password): il negozio, il ruolo e il token JWT da mandare al
/// backend. Il token è null con i dati finti.
typedef SignedIn = ({Tenant tenant, UserRole role, String? accessToken});
