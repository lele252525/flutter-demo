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

  @override
  String get production => 'Production';

  @override
  String get bomsTab => 'Bills of materials';

  @override
  String get workOrdersTab => 'Production orders';

  @override
  String get noBoms =>
      'No bills of materials yet. Create them in the web back office.';

  @override
  String get noWorkOrders => 'No production orders.';

  @override
  String get bomStatusDraft => 'Draft';

  @override
  String get bomStatusReleased => 'Released';

  @override
  String get bomStatusObsolete => 'Obsolete';

  @override
  String get woStatusDraft => 'Draft';

  @override
  String get woStatusCompleted => 'Produced';

  @override
  String get woStatusReversed => 'Reversed';

  @override
  String bomVersion(int version) {
    return 'version $version';
  }

  @override
  String componentCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count components',
      one: '1 component',
    );
    return '$_temp0';
  }

  @override
  String get configurableBadge => 'Configurable';

  @override
  String get standardCostPerPiece => 'Standard cost per piece';

  @override
  String get materialsLabel => 'Materials';

  @override
  String get labourLabel => 'Labour';

  @override
  String get timePerPiece => 'Time per piece';

  @override
  String minutesShort(String minutes) {
    return '$minutes min';
  }

  @override
  String bomComponents(String quantity) {
    return 'Components for $quantity';
  }

  @override
  String get bomOperations => 'Operations';

  @override
  String get optionalComponent => 'optional';

  @override
  String alternativeComponent(String group) {
    return 'alternative $group';
  }

  @override
  String scrapPercent(String percent) {
    return 'scrap $percent %';
  }

  @override
  String get costsByCategory => 'Materials by category';

  @override
  String get produce => 'Produce';

  @override
  String get quantityToProduce => 'Quantity to produce';

  @override
  String get requirementsTitle => 'What you need';

  @override
  String requirementLine(String needed, String stock) {
    return 'need $needed · in stock $stock';
  }

  @override
  String reservedLine(String quantity) {
    return '$quantity already reserved';
  }

  @override
  String shortageLine(String quantity) {
    return '$quantity missing';
  }

  @override
  String get allAvailable => 'Everything is available.';

  @override
  String get somethingMissing =>
      'Something is missing: check the components in red.';

  @override
  String get produceNow => 'Produce now';

  @override
  String get saveAsDraft => 'Save as draft';

  @override
  String productionRecorded(String number) {
    return 'Production recorded: $number';
  }

  @override
  String draftOrderCreated(String number) {
    return 'Order $number saved as draft: components reserved';
  }

  @override
  String get configurableNote =>
      'Configurable bill of materials: the app produces the default configuration. Use the web back office to choose variants.';

  @override
  String get draftBomNote =>
      'Draft bill of materials: only the released version can be produced.';

  @override
  String get confirmProduction => 'Confirm production';

  @override
  String get confirmProductionMessage =>
      'Components leave the warehouse and the product comes in. Confirm?';

  @override
  String get actualCostPerPiece => 'Actual cost per piece';

  @override
  String get materialsUsed => 'Materials used';

  @override
  String get materialsReserved => 'Reserved materials';

  @override
  String get stockEntryLabel => 'Stock entry';

  @override
  String get draftOrderNote =>
      'This is a draft: components are reserved but stock has not changed yet.';

  @override
  String reversedNote(String reason) {
    return 'Production reversed: $reason';
  }

  @override
  String get itemBom => 'Bill of materials';

  @override
  String productionOf(String quantity, String item) {
    return '$quantity of $item';
  }

  @override
  String get purchasing => 'Purchasing';

  @override
  String get purchaseOrdersTab => 'Orders';

  @override
  String get toOrderTab => 'To order';

  @override
  String get suppliersTab => 'Suppliers';

  @override
  String get filterOpenOrders => 'To receive';

  @override
  String get filterLateOrders => 'Late';

  @override
  String get filterDraftOrders => 'Drafts';

  @override
  String get noPurchaseOrders => 'No orders';

  @override
  String get poStatusDraft => 'Draft';

  @override
  String get poStatusToReceive => 'To receive';

  @override
  String get poStatusCompleted => 'Received';

  @override
  String get poStatusClosed => 'Closed';

  @override
  String get poStatusCancelled => 'Cancelled';

  @override
  String get poLate => 'Late';

  @override
  String receivedPercent(String pct) {
    return '$pct% received';
  }

  @override
  String deliveryOn(String date) {
    return 'delivery $date';
  }

  @override
  String get confirmPurchaseOrder => 'Confirm order';

  @override
  String get confirmPurchaseOrderMessage =>
      'Once confirmed, the goods show as incoming. Confirm?';

  @override
  String purchaseOrderConfirmed(String name) {
    return 'Order $name confirmed';
  }

  @override
  String get receiveGoodsFromOrder => 'Receive goods';

  @override
  String get draftPurchaseOrderNote =>
      'This is a draft: confirm it when you send the order to the supplier.';

  @override
  String get lateOrderNote =>
      'The expected delivery date has passed and some goods are still missing.';

  @override
  String get orderTotal => 'Total';

  @override
  String get netTotalLabel => 'Net total';

  @override
  String get scheduleDateLabel => 'Expected delivery';

  @override
  String get receivedLabel => 'Received';

  @override
  String get supplierReference => 'Supplier reference';

  @override
  String get supplierLabel => 'Supplier';

  @override
  String get orderLines => 'Ordered items';

  @override
  String receivedOf(String received, String qty) {
    return 'received $received of $qty';
  }

  @override
  String supplierCode(String code) {
    return 'supplier code $code';
  }

  @override
  String get deliveryNoteLabel => 'Supplier delivery note (optional)';

  @override
  String get allArrived => 'All arrived';

  @override
  String get resetQuantities => 'Reset and count';

  @override
  String pendingQty(String qty) {
    return 'to receive $qty';
  }

  @override
  String get confirmGoodsReceipt => 'Confirm receipt';

  @override
  String get confirmGoodsReceiptMessage =>
      'The goods go into stock at the order price. Confirm?';

  @override
  String goodsReceived(String name) {
    return 'Goods received: $name';
  }

  @override
  String get nothingToReceive => 'There is nothing to receive for this order.';

  @override
  String notInOrder(String name) {
    return '$name is not in this order';
  }

  @override
  String scannedCount(String name, String qty, String pending) {
    return '$name · $qty of $pending';
  }

  @override
  String get receiveHint =>
      'Each scan adds one unit of the line: to count the goods, first tap «Reset and count». Hand-picked batches and serial numbers are entered from the web back office.';

  @override
  String get decrease => 'Decrease';

  @override
  String get increase => 'Increase';

  @override
  String get ok => 'OK';

  @override
  String get proposalsEmpty =>
      'Nothing to order: no item to buy is below its reorder level.';

  @override
  String get noSupplierYet =>
      'No usual supplier: choose one from the web back office';

  @override
  String stockNowShort(String qty) {
    return 'in stock $qty';
  }

  @override
  String missingQty(String qty) {
    return 'missing $qty';
  }

  @override
  String get orderQuantity => 'Quantity to order';

  @override
  String createOrdersButton(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Create draft orders ($count items)',
      one: 'Create draft order (1 item)',
      zero: 'Choose what to order',
    );
    return '$_temp0';
  }

  @override
  String ordersCreated(String names) {
    return 'Draft orders created: $names';
  }

  @override
  String get searchSuppliers => 'Search a supplier';

  @override
  String get noSuppliers => 'No suppliers. Add them from the web back office.';

  @override
  String openOrdersCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count open orders',
      one: '1 open order',
    );
    return '$_temp0';
  }

  @override
  String get taxIdLabel => 'VAT no.';

  @override
  String get paymentTermsLabel => 'Payment';

  @override
  String leadTimeDays(int days) {
    String _temp0 = intl.Intl.pluralLogic(
      days,
      locale: localeName,
      other: 'Delivery in $days days',
      one: 'Delivery in 1 day',
    );
    return '$_temp0';
  }

  @override
  String get contactLabel => 'Contact';

  @override
  String get supplierItemsTitle => 'Items and prices';

  @override
  String get supplierOrdersTitle => 'Orders';

  @override
  String get noSupplierItems => 'No items with agreed prices.';

  @override
  String lastPaid(String price) {
    return 'last paid $price';
  }

  @override
  String missingBatch(String name) {
    return 'Missing batch for $name';
  }

  @override
  String get serialsOnWeb =>
      'It needs serial numbers: receive it from the web back office.';

  @override
  String get selling => 'Sales';

  @override
  String get salesOrdersTab => 'Orders';

  @override
  String get deliveryNotesTab => 'Delivery notes';

  @override
  String get customersTab => 'Customers';

  @override
  String get filterToDeliver => 'To deliver';

  @override
  String get noSalesOrders => 'No customer orders';

  @override
  String get soStatusDraft => 'Draft';

  @override
  String get soStatusToDeliver => 'To deliver';

  @override
  String get soStatusToDeliverBilled => 'To deliver (billed)';

  @override
  String get soStatusToBill => 'To bill';

  @override
  String get soStatusCompleted => 'Completed';

  @override
  String get soStatusClosed => 'Closed';

  @override
  String get soStatusCancelled => 'Cancelled';

  @override
  String get dnStatusDraft => 'Draft';

  @override
  String get dnStatusToBill => 'To bill';

  @override
  String get dnStatusCompleted => 'Billed';

  @override
  String get dnStatusCancelled => 'Cancelled';

  @override
  String get dnFilterReturns => 'Returns';

  @override
  String get noDeliveryNotes => 'No delivery notes';

  @override
  String deliveredPercent(String percent) {
    return '$percent % delivered';
  }

  @override
  String get returnBadge => 'return';

  @override
  String packagesCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count packages',
      one: '1 package',
    );
    return '$_temp0';
  }

  @override
  String get searchCustomers => 'Search customer, VAT number, city';

  @override
  String get noCustomers => 'No customers. Add them from the web back office.';

  @override
  String toDeliverCount(int count) {
    return '$count to deliver';
  }

  @override
  String get confirmSalesOrder => 'Confirm order';

  @override
  String get confirmSalesOrderMessage =>
      'Once confirmed, the order reserves the goods for the customer.';

  @override
  String salesOrderConfirmed(String name) {
    return 'Order $name confirmed';
  }

  @override
  String get shipGoods => 'Pick and ship';

  @override
  String get customerLabel => 'Customer';

  @override
  String get draftSalesOrderNote =>
      'This is a draft: confirm it when the customer confirms the order.';

  @override
  String get lateSalesOrderNote =>
      'The delivery date has passed: the customer is waiting.';

  @override
  String get requestedDelivery => 'Requested delivery';

  @override
  String get deliveredLabel => 'Delivered';

  @override
  String get customerReference => 'Your reference';

  @override
  String deliveredOf(String delivered, String qty) {
    return '$delivered of $qty delivered';
  }

  @override
  String get sellingOnWeb =>
      'Quotations, invoices and payments are managed in the web back office.';

  @override
  String alreadyPicked(String name) {
    return '$name: everything pending is already picked';
  }

  @override
  String get confirmShipment => 'Issue delivery note';

  @override
  String get confirmShipmentMessage =>
      'The delivery note gets its number and the goods leave the warehouse. Batches expiring first go first.';

  @override
  String goodsShipped(String name) {
    return 'Delivery note $name issued';
  }

  @override
  String get nothingToShip => 'Nothing to deliver for this order.';

  @override
  String serialsShipOnWeb(String name) {
    return '$name needs serial numbers: ship it from the web back office.';
  }

  @override
  String get allToShip => 'Everything pending';

  @override
  String pendingToDeliver(String qty) {
    return '$qty to deliver';
  }

  @override
  String get transportSection => 'Transport';

  @override
  String get transportByLabel => 'Transport by';

  @override
  String get transportBySender => 'Sender';

  @override
  String get transportByRecipient => 'Recipient';

  @override
  String get transportByCarrier => 'Carrier';

  @override
  String get carrierLabel => 'Carrier';

  @override
  String get packagesLabel => 'Packages';

  @override
  String get grossWeightLabel => 'Gross weight (kg)';

  @override
  String get goodsAppearanceLabel => 'Appearance of goods';

  @override
  String get goodsAppearanceHint => 'e.g. boxes, bags';

  @override
  String get shipHint =>
      'If stock is short, the proposed quantity stops at what is available. Printing, returns and invoicing are in the web back office.';

  @override
  String get deliveryNoteOnWeb =>
      'Printing, customer returns and invoicing are in the web back office.';

  @override
  String deliveryNoteNumber(String name) {
    return 'Delivery note no. $name';
  }

  @override
  String get deliveryNoteDraft => 'Draft delivery note';

  @override
  String returnOf(String name) {
    return 'return of $name';
  }

  @override
  String get transportReasonLabel => 'Reason';

  @override
  String get shippedGoods => 'Shipped goods';

  @override
  String batchesUsed(String batches) {
    return 'batches $batches';
  }

  @override
  String returnedQty(String qty) {
    return '$qty returned';
  }

  @override
  String stockEntryRef(String name) {
    return 'Stock entry $name';
  }

  @override
  String vatNumber(String value) {
    return 'VAT $value';
  }

  @override
  String fiscalCodeShort(String value) {
    return 'Tax code $value';
  }

  @override
  String get discountLabel => 'Discount';

  @override
  String get priceListLabel => 'Price list';

  @override
  String get sdiCodeLabel => 'SDI code';

  @override
  String get phoneLabel => 'Phone';

  @override
  String get pecLabel => 'Certified email';

  @override
  String get contactPersonLabel => 'Contact';

  @override
  String get customerOrders => 'Orders';

  @override
  String get recentDeliveryNotes => 'Latest delivery notes';
}
