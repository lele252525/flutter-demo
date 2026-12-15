// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Italian (`it`).
class AppLocalizationsIt extends AppLocalizations {
  AppLocalizationsIt([String locale = 'it']) : super(locale);

  @override
  String get appTitle => 'App Negozi';

  @override
  String get welcomeTitle => 'Benvenuto';

  @override
  String get welcomeSubtitle =>
      'Inserisci il codice adesione del negozio oppure scansiona il QR code che trovi in cassa. Lo farai una volta sola.';

  @override
  String get storeCodeLabel => 'Codice adesione';

  @override
  String get demoCodesHint => 'Demo: OTTICAROSSI oppure BOUTIQUEANNA';

  @override
  String get enterButton => 'Entra';

  @override
  String get scanQrButton => 'Scansiona QR code';

  @override
  String get merchantLoginButton => 'Sono un commerciante';

  @override
  String get tenantNotFound => 'Nessun negozio con questo codice adesione';

  @override
  String get loginTitle => 'Accesso commercianti';

  @override
  String get emailLabel => 'Email';

  @override
  String get passwordLabel => 'Password';

  @override
  String get loginButton => 'Accedi';

  @override
  String get demoLoginHint =>
      'Demo: titolare@demo.it, staff@demo.it o multi@demo.it (lavora in due negozi), password demo1234';

  @override
  String get invalidCredentials => 'Email o password non valide';

  @override
  String get scanQrTitle => 'Scansiona il QR code';

  @override
  String get selectTenantTitle => 'Scegli il negozio';

  @override
  String get navShop => 'Vetrina';

  @override
  String get navCatalog => 'Catalogo';

  @override
  String get navPromotions => 'Promozioni';

  @override
  String get navStore => 'Negozio';

  @override
  String get navProfile => 'Profilo';

  @override
  String get customerPreview => 'Anteprima cliente';

  @override
  String get exitPreview => 'Torna alla gestione';

  @override
  String get currentStore => 'Negozio attuale';

  @override
  String get changeStore => 'Cambia negozio';

  @override
  String get logout => 'Esci';

  @override
  String get roleOwner => 'Titolare';

  @override
  String get roleStaff => 'Commesso';

  @override
  String get roleCustomer => 'Cliente';

  @override
  String get noProducts => 'Nessun prodotto disponibile';

  @override
  String get hiddenProduct => 'Nascosto ai clienti';

  @override
  String get addProduct => 'Aggiungi prodotto';

  @override
  String get storeSettingsTitle => 'Impostazioni negozio';

  @override
  String get staffTitle => 'Staff';

  @override
  String get comingSoon => 'In costruzione';

  @override
  String get genericError => 'Qualcosa è andato storto. Riprova.';

  @override
  String get networkError =>
      'Impossibile contattare il server. Controlla la connessione e riprova.';

  @override
  String get retry => 'Riprova';

  @override
  String get sessionExpiredTitle => 'Accesso scaduto';

  @override
  String sessionExpiredMessage(String store) {
    return 'Sono passati 30 giorni dall\'ultimo accesso a $store: inserisci la password e l\'app si aprirà da sola per altri 30 giorni.';
  }

  @override
  String get backToStart => 'Torna all\'inizio';
}
