import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart' show GlobalMaterialLocalizations;
import 'package:intl/intl.dart' as intl;

import 'app_localizations_en.dart';
import 'app_localizations_it.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'l10n/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations)!;
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegates.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        ...GlobalMaterialLocalizations.delegates,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('en'),
    Locale('it'),
  ];

  /// No description provided for @appTitle.
  ///
  /// In it, this message translates to:
  /// **'App Negozi'**
  String get appTitle;

  /// No description provided for @welcomeTitle.
  ///
  /// In it, this message translates to:
  /// **'Benvenuto'**
  String get welcomeTitle;

  /// No description provided for @welcomeSubtitle.
  ///
  /// In it, this message translates to:
  /// **'Inserisci il codice adesione del negozio oppure scansiona il QR code che trovi in cassa. Lo farai una volta sola.'**
  String get welcomeSubtitle;

  /// No description provided for @storeCodeLabel.
  ///
  /// In it, this message translates to:
  /// **'Codice adesione'**
  String get storeCodeLabel;

  /// No description provided for @demoCodesHint.
  ///
  /// In it, this message translates to:
  /// **'Demo: OTTICAROSSI oppure BOUTIQUEANNA'**
  String get demoCodesHint;

  /// No description provided for @enterButton.
  ///
  /// In it, this message translates to:
  /// **'Entra'**
  String get enterButton;

  /// No description provided for @scanQrButton.
  ///
  /// In it, this message translates to:
  /// **'Scansiona QR code'**
  String get scanQrButton;

  /// No description provided for @merchantLoginButton.
  ///
  /// In it, this message translates to:
  /// **'Sono un commerciante'**
  String get merchantLoginButton;

  /// No description provided for @tenantNotFound.
  ///
  /// In it, this message translates to:
  /// **'Nessun negozio con questo codice adesione'**
  String get tenantNotFound;

  /// No description provided for @loginTitle.
  ///
  /// In it, this message translates to:
  /// **'Accesso commercianti'**
  String get loginTitle;

  /// No description provided for @emailLabel.
  ///
  /// In it, this message translates to:
  /// **'Email'**
  String get emailLabel;

  /// No description provided for @passwordLabel.
  ///
  /// In it, this message translates to:
  /// **'Password'**
  String get passwordLabel;

  /// No description provided for @loginButton.
  ///
  /// In it, this message translates to:
  /// **'Accedi'**
  String get loginButton;

  /// No description provided for @demoLoginHint.
  ///
  /// In it, this message translates to:
  /// **'Demo: titolare@demo.it, staff@demo.it o multi@demo.it (lavora in due negozi), password demo1234'**
  String get demoLoginHint;

  /// No description provided for @invalidCredentials.
  ///
  /// In it, this message translates to:
  /// **'Email o password non valide'**
  String get invalidCredentials;

  /// No description provided for @scanQrTitle.
  ///
  /// In it, this message translates to:
  /// **'Scansiona il QR code'**
  String get scanQrTitle;

  /// No description provided for @selectTenantTitle.
  ///
  /// In it, this message translates to:
  /// **'Scegli il negozio'**
  String get selectTenantTitle;

  /// No description provided for @navShop.
  ///
  /// In it, this message translates to:
  /// **'Vetrina'**
  String get navShop;

  /// No description provided for @navCatalog.
  ///
  /// In it, this message translates to:
  /// **'Catalogo'**
  String get navCatalog;

  /// No description provided for @navPromotions.
  ///
  /// In it, this message translates to:
  /// **'Promozioni'**
  String get navPromotions;

  /// No description provided for @navStore.
  ///
  /// In it, this message translates to:
  /// **'Negozio'**
  String get navStore;

  /// No description provided for @navProfile.
  ///
  /// In it, this message translates to:
  /// **'Profilo'**
  String get navProfile;

  /// No description provided for @customerPreview.
  ///
  /// In it, this message translates to:
  /// **'Anteprima cliente'**
  String get customerPreview;

  /// No description provided for @exitPreview.
  ///
  /// In it, this message translates to:
  /// **'Torna alla gestione'**
  String get exitPreview;

  /// No description provided for @currentStore.
  ///
  /// In it, this message translates to:
  /// **'Negozio attuale'**
  String get currentStore;

  /// No description provided for @changeStore.
  ///
  /// In it, this message translates to:
  /// **'Cambia negozio'**
  String get changeStore;

  /// No description provided for @logout.
  ///
  /// In it, this message translates to:
  /// **'Esci'**
  String get logout;

  /// No description provided for @roleOwner.
  ///
  /// In it, this message translates to:
  /// **'Titolare'**
  String get roleOwner;

  /// No description provided for @roleStaff.
  ///
  /// In it, this message translates to:
  /// **'Commesso'**
  String get roleStaff;

  /// No description provided for @roleCustomer.
  ///
  /// In it, this message translates to:
  /// **'Cliente'**
  String get roleCustomer;

  /// No description provided for @noProducts.
  ///
  /// In it, this message translates to:
  /// **'Nessun prodotto disponibile'**
  String get noProducts;

  /// No description provided for @hiddenProduct.
  ///
  /// In it, this message translates to:
  /// **'Nascosto ai clienti'**
  String get hiddenProduct;

  /// No description provided for @addProduct.
  ///
  /// In it, this message translates to:
  /// **'Aggiungi prodotto'**
  String get addProduct;

  /// No description provided for @storeSettingsTitle.
  ///
  /// In it, this message translates to:
  /// **'Impostazioni negozio'**
  String get storeSettingsTitle;

  /// No description provided for @staffTitle.
  ///
  /// In it, this message translates to:
  /// **'Staff'**
  String get staffTitle;

  /// No description provided for @comingSoon.
  ///
  /// In it, this message translates to:
  /// **'In costruzione'**
  String get comingSoon;

  /// No description provided for @genericError.
  ///
  /// In it, this message translates to:
  /// **'Qualcosa è andato storto. Riprova.'**
  String get genericError;

  /// No description provided for @networkError.
  ///
  /// In it, this message translates to:
  /// **'Impossibile contattare il server. Controlla la connessione e riprova.'**
  String get networkError;

  /// No description provided for @retry.
  ///
  /// In it, this message translates to:
  /// **'Riprova'**
  String get retry;

  /// No description provided for @sessionExpiredTitle.
  ///
  /// In it, this message translates to:
  /// **'Accesso scaduto'**
  String get sessionExpiredTitle;

  /// No description provided for @sessionExpiredMessage.
  ///
  /// In it, this message translates to:
  /// **'Sono passati 30 giorni dall\'ultimo accesso a {store}: inserisci la password e l\'app si aprirà da sola per altri 30 giorni.'**
  String sessionExpiredMessage(String store);

  /// No description provided for @backToStart.
  ///
  /// In it, this message translates to:
  /// **'Torna all\'inizio'**
  String get backToStart;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['en', 'it'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'en':
      return AppLocalizationsEn();
    case 'it':
      return AppLocalizationsIt();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
