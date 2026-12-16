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

  @override
  String get navStock => 'Stock';

  @override
  String get stockSearchHint => 'Search by name, code or barcode';

  @override
  String get scanBarcode => 'Scan barcode';

  @override
  String get noItems => 'No items';

  @override
  String get outOfStock => 'Out of stock';

  @override
  String get service => 'Service';

  @override
  String get receiveGoods => 'Receive goods';

  @override
  String barcodeNotFound(String code) {
    return 'No item with code $code';
  }

  @override
  String get itemStock => 'Stock';

  @override
  String get itemPrices => 'Prices';

  @override
  String get itemBarcodes => 'Barcodes';

  @override
  String get itemPacks => 'Packs';

  @override
  String packContains(String pack, String qty, String unit) {
    return '1 $pack = $qty $unit';
  }

  @override
  String get recentMovements => 'Recent movements';

  @override
  String get noMovements => 'No movements yet';

  @override
  String get stocktake => 'Stocktake';

  @override
  String balanceAfter(String qty) {
    return 'balance $qty';
  }

  @override
  String get unitCost => 'Unit cost';

  @override
  String get stockValue => 'Value';

  @override
  String get sellingPrice => 'Selling price';

  @override
  String get purchaseCost => 'Purchase cost';

  @override
  String get noStock => 'Nothing in stock';

  @override
  String get receiptTitle => 'Receive goods';

  @override
  String get receiptWarehouse => 'Warehouse';

  @override
  String get receiptEmpty =>
      'Scan barcodes with the camera or search for items: they appear below.';

  @override
  String get searchItem => 'Search item';

  @override
  String get quantity => 'Quantity';

  @override
  String get unit => 'Unit';

  @override
  String get unitCostOptional => 'Unit cost (€)';

  @override
  String get costAuto => 'automatic';

  @override
  String get receiptNotes => 'Notes';

  @override
  String confirmReceipt(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Confirm receipt ($count lines)',
      one: 'Confirm receipt (1 line)',
    );
    return '$_temp0';
  }

  @override
  String receiptDone(String number) {
    return 'Receipt $number saved';
  }

  @override
  String get removeLine => 'Remove line';

  @override
  String get scannerTitle => 'Scan code';

  @override
  String get scannerHint => 'Point the camera at the barcode';

  @override
  String get typeCode => 'Or type the code';

  @override
  String get use => 'Use';

  @override
  String get cameraUnavailable => 'Camera not available: type the code below.';

  @override
  String scannedAdded(String name) {
    return 'Added: $name';
  }

  @override
  String get done => 'Done';

  @override
  String get discardReceiptTitle => 'Leave without saving?';

  @override
  String get discardReceiptMessage =>
      'The receipt has not been confirmed: the lines will be lost.';

  @override
  String get discard => 'Leave';

  @override
  String get cancel => 'Cancel';

  @override
  String get totalStock => 'In stock';

  @override
  String get torch => 'Torch';

  @override
  String get scanShort => 'Scan';

  @override
  String get filterAll => 'All';

  @override
  String get filterBelowReorder => 'Below reorder';

  @override
  String get filterExpiring => 'Expiring';

  @override
  String get filterTemplates => 'Templates';

  @override
  String get belowReorder => 'Below reorder';

  @override
  String get templateBadge => 'Template';

  @override
  String get batchBadge => 'Batches';

  @override
  String get serialBadge => 'Serials';

  @override
  String variantCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count variants',
      one: '1 variant',
    );
    return '$_temp0';
  }

  @override
  String variantOf(String name) {
    return 'Variant of $name';
  }

  @override
  String get batchTracked => 'Batch tracked';

  @override
  String get withExpiry => 'With expiry';

  @override
  String get serialTracked => 'Serial numbers';

  @override
  String get itemBatches => 'Batches in stock';

  @override
  String get noBatches => 'No batch in stock';

  @override
  String itemSerials(int count) {
    return 'Serial numbers in stock ($count)';
  }

  @override
  String get itemVariants => 'Variants';

  @override
  String get noVariants =>
      'This template has no variants yet: create them in the web back office.';

  @override
  String expiresOn(String date) {
    return 'Expires on $date';
  }

  @override
  String expiresIn(int days) {
    String _temp0 = intl.Intl.pluralLogic(
      days,
      locale: localeName,
      other: 'in $days days',
      one: 'expires tomorrow',
      zero: 'expires today',
    );
    return '$_temp0';
  }

  @override
  String expiredAgo(int days) {
    String _temp0 = intl.Intl.pluralLogic(
      days,
      locale: localeName,
      other: 'expired $days days ago',
      one: 'expired yesterday',
    );
    return '$_temp0';
  }

  @override
  String get noExpiry => 'No expiry';

  @override
  String projectedStock(String qty) {
    return 'Projected $qty';
  }

  @override
  String reorderBelow(String qty) {
    return 'reorder below $qty';
  }

  @override
  String get noExpiringBatches => 'No batch is expiring. Well done!';

  @override
  String get noBelowReorder => 'Nothing to reorder.';

  @override
  String get batchLabel => 'Batch';

  @override
  String get batchAutoHint => 'Empty = automatic batch';

  @override
  String get batchRequiredHint => 'Batch code';

  @override
  String get expiryDate => 'Expiry';

  @override
  String get chooseExpiry => 'Choose the expiry date';

  @override
  String get serialNumbers => 'Serial numbers';

  @override
  String serialsOfQty(int count, int qty) {
    return '$count of $qty';
  }

  @override
  String get serialsAutoHint => 'Empty: numbered automatically';

  @override
  String get scanSerials => 'Scan serial numbers';

  @override
  String get typeSerial => 'Type a serial number';

  @override
  String get add => 'Add';

  @override
  String serialAdded(String serial) {
    return 'Added serial $serial';
  }

  @override
  String serialDuplicate(String serial) {
    return '$serial is already there';
  }

  @override
  String removeSerial(String serial) {
    return 'Remove $serial';
  }

  @override
  String get chooseVariant => 'Choose the variant';
}
