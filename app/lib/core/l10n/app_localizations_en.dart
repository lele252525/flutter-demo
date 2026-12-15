// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get appTitle => 'Shops App';

  @override
  String get welcomeTitle => 'Welcome';

  @override
  String get welcomeSubtitle =>
      'Enter the store\'s membership code or scan the QR code at the checkout. You\'ll only do it once.';

  @override
  String get storeCodeLabel => 'Membership code';

  @override
  String get demoCodesHint => 'Demo: OTTICAROSSI or BOUTIQUEANNA';

  @override
  String get enterButton => 'Enter';

  @override
  String get scanQrButton => 'Scan QR code';

  @override
  String get merchantLoginButton => 'I\'m a merchant';

  @override
  String get tenantNotFound => 'No store with this membership code';

  @override
  String get loginTitle => 'Merchant sign in';

  @override
  String get emailLabel => 'Email';

  @override
  String get passwordLabel => 'Password';

  @override
  String get loginButton => 'Sign in';

  @override
  String get demoLoginHint =>
      'Demo: titolare@demo.it, staff@demo.it or multi@demo.it (works in two stores), password demo1234';

  @override
  String get invalidCredentials => 'Invalid email or password';

  @override
  String get scanQrTitle => 'Scan the QR code';

  @override
  String get selectTenantTitle => 'Choose the store';

  @override
  String get navShop => 'Shop';

  @override
  String get navCatalog => 'Catalog';

  @override
  String get navPromotions => 'Promotions';

  @override
  String get navStore => 'Store';

  @override
  String get navProfile => 'Profile';

  @override
  String get customerPreview => 'Customer preview';

  @override
  String get exitPreview => 'Back to management';

  @override
  String get currentStore => 'Current store';

  @override
  String get changeStore => 'Change store';

  @override
  String get logout => 'Sign out';

  @override
  String get roleOwner => 'Owner';

  @override
  String get roleStaff => 'Staff';

  @override
  String get roleCustomer => 'Customer';

  @override
  String get noProducts => 'No products available';

  @override
  String get hiddenProduct => 'Hidden from customers';

  @override
  String get addProduct => 'Add product';

  @override
  String get storeSettingsTitle => 'Store settings';

  @override
  String get staffTitle => 'Staff';

  @override
  String get comingSoon => 'Coming soon';

  @override
  String get genericError => 'Something went wrong. Please try again.';

  @override
  String get networkError =>
      'Can\'t reach the server. Check your connection and try again.';

  @override
  String get retry => 'Retry';

  @override
  String get sessionExpiredTitle => 'Sign-in expired';

  @override
  String sessionExpiredMessage(String store) {
    return 'It\'s been 30 days since you last signed in to $store: enter your password and the app will open on its own for another 30 days.';
  }

  @override
  String get backToStart => 'Back to start';
}
