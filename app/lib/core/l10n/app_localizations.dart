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

  /// No description provided for @navStock.
  ///
  /// In it, this message translates to:
  /// **'Magazzino'**
  String get navStock;

  /// No description provided for @stockSearchHint.
  ///
  /// In it, this message translates to:
  /// **'Cerca per nome, codice o codice a barre'**
  String get stockSearchHint;

  /// No description provided for @scanBarcode.
  ///
  /// In it, this message translates to:
  /// **'Leggi codice a barre'**
  String get scanBarcode;

  /// No description provided for @noItems.
  ///
  /// In it, this message translates to:
  /// **'Nessun articolo'**
  String get noItems;

  /// No description provided for @outOfStock.
  ///
  /// In it, this message translates to:
  /// **'Esaurito'**
  String get outOfStock;

  /// No description provided for @service.
  ///
  /// In it, this message translates to:
  /// **'Servizio'**
  String get service;

  /// No description provided for @receiveGoods.
  ///
  /// In it, this message translates to:
  /// **'Carica merce'**
  String get receiveGoods;

  /// No description provided for @barcodeNotFound.
  ///
  /// In it, this message translates to:
  /// **'Nessun articolo con il codice {code}'**
  String barcodeNotFound(String code);

  /// No description provided for @itemStock.
  ///
  /// In it, this message translates to:
  /// **'Giacenza'**
  String get itemStock;

  /// No description provided for @itemPrices.
  ///
  /// In it, this message translates to:
  /// **'Prezzi'**
  String get itemPrices;

  /// No description provided for @itemBarcodes.
  ///
  /// In it, this message translates to:
  /// **'Codici a barre'**
  String get itemBarcodes;

  /// No description provided for @itemPacks.
  ///
  /// In it, this message translates to:
  /// **'Confezioni'**
  String get itemPacks;

  /// No description provided for @packContains.
  ///
  /// In it, this message translates to:
  /// **'1 {pack} = {qty} {unit}'**
  String packContains(String pack, String qty, String unit);

  /// No description provided for @recentMovements.
  ///
  /// In it, this message translates to:
  /// **'Ultimi movimenti'**
  String get recentMovements;

  /// No description provided for @noMovements.
  ///
  /// In it, this message translates to:
  /// **'Ancora nessun movimento'**
  String get noMovements;

  /// No description provided for @stocktake.
  ///
  /// In it, this message translates to:
  /// **'Inventario'**
  String get stocktake;

  /// No description provided for @balanceAfter.
  ///
  /// In it, this message translates to:
  /// **'saldo {qty}'**
  String balanceAfter(String qty);

  /// No description provided for @unitCost.
  ///
  /// In it, this message translates to:
  /// **'Costo unitario'**
  String get unitCost;

  /// No description provided for @stockValue.
  ///
  /// In it, this message translates to:
  /// **'Valore'**
  String get stockValue;

  /// No description provided for @sellingPrice.
  ///
  /// In it, this message translates to:
  /// **'Prezzo di vendita'**
  String get sellingPrice;

  /// No description provided for @purchaseCost.
  ///
  /// In it, this message translates to:
  /// **'Costo d\'acquisto'**
  String get purchaseCost;

  /// No description provided for @noStock.
  ///
  /// In it, this message translates to:
  /// **'Nessuna merce in magazzino'**
  String get noStock;

  /// No description provided for @receiptTitle.
  ///
  /// In it, this message translates to:
  /// **'Carico merce'**
  String get receiptTitle;

  /// No description provided for @receiptWarehouse.
  ///
  /// In it, this message translates to:
  /// **'Magazzino'**
  String get receiptWarehouse;

  /// No description provided for @receiptEmpty.
  ///
  /// In it, this message translates to:
  /// **'Leggi i codici a barre con la fotocamera o cerca gli articoli: compaiono qui sotto.'**
  String get receiptEmpty;

  /// No description provided for @searchItem.
  ///
  /// In it, this message translates to:
  /// **'Cerca articolo'**
  String get searchItem;

  /// No description provided for @quantity.
  ///
  /// In it, this message translates to:
  /// **'Quantità'**
  String get quantity;

  /// No description provided for @unit.
  ///
  /// In it, this message translates to:
  /// **'Unità'**
  String get unit;

  /// No description provided for @unitCostOptional.
  ///
  /// In it, this message translates to:
  /// **'Costo unitario (€)'**
  String get unitCostOptional;

  /// No description provided for @costAuto.
  ///
  /// In it, this message translates to:
  /// **'automatico'**
  String get costAuto;

  /// No description provided for @receiptNotes.
  ///
  /// In it, this message translates to:
  /// **'Note'**
  String get receiptNotes;

  /// No description provided for @confirmReceipt.
  ///
  /// In it, this message translates to:
  /// **'{count, plural, =1{Conferma carico (1 riga)} other{Conferma carico ({count} righe)}}'**
  String confirmReceipt(int count);

  /// No description provided for @receiptDone.
  ///
  /// In it, this message translates to:
  /// **'Carico {number} registrato'**
  String receiptDone(String number);

  /// No description provided for @removeLine.
  ///
  /// In it, this message translates to:
  /// **'Togli la riga'**
  String get removeLine;

  /// No description provided for @scannerTitle.
  ///
  /// In it, this message translates to:
  /// **'Leggi il codice'**
  String get scannerTitle;

  /// No description provided for @scannerHint.
  ///
  /// In it, this message translates to:
  /// **'Inquadra il codice a barre'**
  String get scannerHint;

  /// No description provided for @typeCode.
  ///
  /// In it, this message translates to:
  /// **'Oppure scrivi il codice'**
  String get typeCode;

  /// No description provided for @use.
  ///
  /// In it, this message translates to:
  /// **'Usa'**
  String get use;

  /// No description provided for @cameraUnavailable.
  ///
  /// In it, this message translates to:
  /// **'Fotocamera non disponibile: scrivi il codice qui sotto.'**
  String get cameraUnavailable;

  /// No description provided for @scannedAdded.
  ///
  /// In it, this message translates to:
  /// **'Aggiunto: {name}'**
  String scannedAdded(String name);

  /// No description provided for @done.
  ///
  /// In it, this message translates to:
  /// **'Fatto'**
  String get done;

  /// No description provided for @discardReceiptTitle.
  ///
  /// In it, this message translates to:
  /// **'Uscire senza registrare?'**
  String get discardReceiptTitle;

  /// No description provided for @discardReceiptMessage.
  ///
  /// In it, this message translates to:
  /// **'Il carico non è stato confermato: le righe andranno perse.'**
  String get discardReceiptMessage;

  /// No description provided for @discard.
  ///
  /// In it, this message translates to:
  /// **'Esci'**
  String get discard;

  /// No description provided for @cancel.
  ///
  /// In it, this message translates to:
  /// **'Annulla'**
  String get cancel;

  /// No description provided for @totalStock.
  ///
  /// In it, this message translates to:
  /// **'In magazzino'**
  String get totalStock;

  /// No description provided for @torch.
  ///
  /// In it, this message translates to:
  /// **'Torcia'**
  String get torch;

  /// No description provided for @scanShort.
  ///
  /// In it, this message translates to:
  /// **'Leggi codice'**
  String get scanShort;

  /// No description provided for @filterAll.
  ///
  /// In it, this message translates to:
  /// **'Tutti'**
  String get filterAll;

  /// No description provided for @filterBelowReorder.
  ///
  /// In it, this message translates to:
  /// **'Sottoscorta'**
  String get filterBelowReorder;

  /// No description provided for @filterExpiring.
  ///
  /// In it, this message translates to:
  /// **'In scadenza'**
  String get filterExpiring;

  /// No description provided for @filterTemplates.
  ///
  /// In it, this message translates to:
  /// **'Modelli'**
  String get filterTemplates;

  /// No description provided for @belowReorder.
  ///
  /// In it, this message translates to:
  /// **'Sottoscorta'**
  String get belowReorder;

  /// No description provided for @templateBadge.
  ///
  /// In it, this message translates to:
  /// **'Modello'**
  String get templateBadge;

  /// No description provided for @batchBadge.
  ///
  /// In it, this message translates to:
  /// **'Lotti'**
  String get batchBadge;

  /// No description provided for @serialBadge.
  ///
  /// In it, this message translates to:
  /// **'Seriali'**
  String get serialBadge;

  /// No description provided for @variantCount.
  ///
  /// In it, this message translates to:
  /// **'{count, plural, =1{1 variante} other{{count} varianti}}'**
  String variantCount(int count);

  /// No description provided for @variantOf.
  ///
  /// In it, this message translates to:
  /// **'Variante di {name}'**
  String variantOf(String name);

  /// No description provided for @batchTracked.
  ///
  /// In it, this message translates to:
  /// **'A lotti'**
  String get batchTracked;

  /// No description provided for @withExpiry.
  ///
  /// In it, this message translates to:
  /// **'Con scadenza'**
  String get withExpiry;

  /// No description provided for @serialTracked.
  ///
  /// In it, this message translates to:
  /// **'Con numeri di serie'**
  String get serialTracked;

  /// No description provided for @itemBatches.
  ///
  /// In it, this message translates to:
  /// **'Lotti in magazzino'**
  String get itemBatches;

  /// No description provided for @noBatches.
  ///
  /// In it, this message translates to:
  /// **'Nessun lotto con merce'**
  String get noBatches;

  /// No description provided for @itemSerials.
  ///
  /// In it, this message translates to:
  /// **'Numeri di serie in magazzino ({count})'**
  String itemSerials(int count);

  /// No description provided for @itemVariants.
  ///
  /// In it, this message translates to:
  /// **'Varianti'**
  String get itemVariants;

  /// No description provided for @noVariants.
  ///
  /// In it, this message translates to:
  /// **'Il modello non ha ancora varianti: si creano nel gestionale web.'**
  String get noVariants;

  /// No description provided for @expiresOn.
  ///
  /// In it, this message translates to:
  /// **'Scade il {date}'**
  String expiresOn(String date);

  /// No description provided for @expiresIn.
  ///
  /// In it, this message translates to:
  /// **'{days, plural, =0{scade oggi} =1{scade domani} other{fra {days} giorni}}'**
  String expiresIn(int days);

  /// No description provided for @expiredAgo.
  ///
  /// In it, this message translates to:
  /// **'{days, plural, =1{scaduto ieri} other{scaduto da {days} giorni}}'**
  String expiredAgo(int days);

  /// No description provided for @noExpiry.
  ///
  /// In it, this message translates to:
  /// **'Senza scadenza'**
  String get noExpiry;

  /// No description provided for @projectedStock.
  ///
  /// In it, this message translates to:
  /// **'Previsto {qty}'**
  String projectedStock(String qty);

  /// No description provided for @reorderBelow.
  ///
  /// In it, this message translates to:
  /// **'riordino sotto {qty}'**
  String reorderBelow(String qty);

  /// No description provided for @noExpiringBatches.
  ///
  /// In it, this message translates to:
  /// **'Nessun lotto in scadenza. Bene così!'**
  String get noExpiringBatches;

  /// No description provided for @noBelowReorder.
  ///
  /// In it, this message translates to:
  /// **'Nessun articolo da riordinare.'**
  String get noBelowReorder;

  /// No description provided for @batchLabel.
  ///
  /// In it, this message translates to:
  /// **'Lotto'**
  String get batchLabel;

  /// No description provided for @batchAutoHint.
  ///
  /// In it, this message translates to:
  /// **'Vuoto = lotto automatico'**
  String get batchAutoHint;

  /// No description provided for @batchRequiredHint.
  ///
  /// In it, this message translates to:
  /// **'Codice del lotto'**
  String get batchRequiredHint;

  /// No description provided for @expiryDate.
  ///
  /// In it, this message translates to:
  /// **'Scadenza'**
  String get expiryDate;

  /// No description provided for @chooseExpiry.
  ///
  /// In it, this message translates to:
  /// **'Scegli la scadenza'**
  String get chooseExpiry;

  /// No description provided for @serialNumbers.
  ///
  /// In it, this message translates to:
  /// **'Numeri di serie'**
  String get serialNumbers;

  /// No description provided for @serialsOfQty.
  ///
  /// In it, this message translates to:
  /// **'{count} di {qty}'**
  String serialsOfQty(int count, int qty);

  /// No description provided for @serialsAutoHint.
  ///
  /// In it, this message translates to:
  /// **'Vuoti: si numerano da soli'**
  String get serialsAutoHint;

  /// No description provided for @scanSerials.
  ///
  /// In it, this message translates to:
  /// **'Leggi i numeri di serie'**
  String get scanSerials;

  /// No description provided for @typeSerial.
  ///
  /// In it, this message translates to:
  /// **'Scrivi un numero di serie'**
  String get typeSerial;

  /// No description provided for @add.
  ///
  /// In it, this message translates to:
  /// **'Aggiungi'**
  String get add;

  /// No description provided for @serialAdded.
  ///
  /// In it, this message translates to:
  /// **'Aggiunto il numero {serial}'**
  String serialAdded(String serial);

  /// No description provided for @serialDuplicate.
  ///
  /// In it, this message translates to:
  /// **'{serial} c\'è già'**
  String serialDuplicate(String serial);

  /// No description provided for @removeSerial.
  ///
  /// In it, this message translates to:
  /// **'Togli {serial}'**
  String removeSerial(String serial);

  /// No description provided for @chooseVariant.
  ///
  /// In it, this message translates to:
  /// **'Scegli la variante'**
  String get chooseVariant;

  /// No description provided for @production.
  ///
  /// In it, this message translates to:
  /// **'Produzione'**
  String get production;

  /// No description provided for @bomsTab.
  ///
  /// In it, this message translates to:
  /// **'Distinte base'**
  String get bomsTab;

  /// No description provided for @workOrdersTab.
  ///
  /// In it, this message translates to:
  /// **'Ordini di produzione'**
  String get workOrdersTab;

  /// No description provided for @noBoms.
  ///
  /// In it, this message translates to:
  /// **'Nessuna distinta base. Si creano nel gestionale web.'**
  String get noBoms;

  /// No description provided for @noWorkOrders.
  ///
  /// In it, this message translates to:
  /// **'Nessun ordine di produzione.'**
  String get noWorkOrders;

  /// No description provided for @bomStatusDraft.
  ///
  /// In it, this message translates to:
  /// **'Bozza'**
  String get bomStatusDraft;

  /// No description provided for @bomStatusReleased.
  ///
  /// In it, this message translates to:
  /// **'Rilasciata'**
  String get bomStatusReleased;

  /// No description provided for @bomStatusObsolete.
  ///
  /// In it, this message translates to:
  /// **'Obsoleta'**
  String get bomStatusObsolete;

  /// No description provided for @woStatusDraft.
  ///
  /// In it, this message translates to:
  /// **'Bozza'**
  String get woStatusDraft;

  /// No description provided for @woStatusCompleted.
  ///
  /// In it, this message translates to:
  /// **'Prodotto'**
  String get woStatusCompleted;

  /// No description provided for @woStatusReversed.
  ///
  /// In it, this message translates to:
  /// **'Stornato'**
  String get woStatusReversed;

  /// No description provided for @bomVersion.
  ///
  /// In it, this message translates to:
  /// **'versione {version}'**
  String bomVersion(int version);

  /// No description provided for @componentCount.
  ///
  /// In it, this message translates to:
  /// **'{count, plural, =1{1 componente} other{{count} componenti}}'**
  String componentCount(int count);

  /// No description provided for @configurableBadge.
  ///
  /// In it, this message translates to:
  /// **'Configurabile'**
  String get configurableBadge;

  /// No description provided for @standardCostPerPiece.
  ///
  /// In it, this message translates to:
  /// **'Costo standard al pezzo'**
  String get standardCostPerPiece;

  /// No description provided for @materialsLabel.
  ///
  /// In it, this message translates to:
  /// **'Materiali'**
  String get materialsLabel;

  /// No description provided for @labourLabel.
  ///
  /// In it, this message translates to:
  /// **'Lavorazioni'**
  String get labourLabel;

  /// No description provided for @timePerPiece.
  ///
  /// In it, this message translates to:
  /// **'Tempo al pezzo'**
  String get timePerPiece;

  /// No description provided for @minutesShort.
  ///
  /// In it, this message translates to:
  /// **'{minutes} min'**
  String minutesShort(String minutes);

  /// No description provided for @bomComponents.
  ///
  /// In it, this message translates to:
  /// **'Componenti per {quantity}'**
  String bomComponents(String quantity);

  /// No description provided for @bomOperations.
  ///
  /// In it, this message translates to:
  /// **'Fasi di lavoro'**
  String get bomOperations;

  /// No description provided for @optionalComponent.
  ///
  /// In it, this message translates to:
  /// **'facoltativo'**
  String get optionalComponent;

  /// No description provided for @alternativeComponent.
  ///
  /// In it, this message translates to:
  /// **'alternativa {group}'**
  String alternativeComponent(String group);

  /// No description provided for @scrapPercent.
  ///
  /// In it, this message translates to:
  /// **'scarto {percent} %'**
  String scrapPercent(String percent);

  /// No description provided for @costsByCategory.
  ///
  /// In it, this message translates to:
  /// **'Materiali per categoria'**
  String get costsByCategory;

  /// No description provided for @produce.
  ///
  /// In it, this message translates to:
  /// **'Produci'**
  String get produce;

  /// No description provided for @quantityToProduce.
  ///
  /// In it, this message translates to:
  /// **'Quantità da produrre'**
  String get quantityToProduce;

  /// No description provided for @requirementsTitle.
  ///
  /// In it, this message translates to:
  /// **'Cosa serve'**
  String get requirementsTitle;

  /// No description provided for @requirementLine.
  ///
  /// In it, this message translates to:
  /// **'serve {needed} · ce ne sono {stock}'**
  String requirementLine(String needed, String stock);

  /// No description provided for @reservedLine.
  ///
  /// In it, this message translates to:
  /// **'{quantity} già impegnati'**
  String reservedLine(String quantity);

  /// No description provided for @shortageLine.
  ///
  /// In it, this message translates to:
  /// **'mancano {quantity}'**
  String shortageLine(String quantity);

  /// No description provided for @allAvailable.
  ///
  /// In it, this message translates to:
  /// **'C\'è tutto: si può produrre.'**
  String get allAvailable;

  /// No description provided for @somethingMissing.
  ///
  /// In it, this message translates to:
  /// **'Manca qualcosa: guarda i componenti in rosso.'**
  String get somethingMissing;

  /// No description provided for @produceNow.
  ///
  /// In it, this message translates to:
  /// **'Produci adesso'**
  String get produceNow;

  /// No description provided for @saveAsDraft.
  ///
  /// In it, this message translates to:
  /// **'Crea in bozza'**
  String get saveAsDraft;

  /// No description provided for @productionRecorded.
  ///
  /// In it, this message translates to:
  /// **'Produzione registrata: {number}'**
  String productionRecorded(String number);

  /// No description provided for @draftOrderCreated.
  ///
  /// In it, this message translates to:
  /// **'Ordine {number} in bozza: i componenti sono impegnati'**
  String draftOrderCreated(String number);

  /// No description provided for @configurableNote.
  ///
  /// In it, this message translates to:
  /// **'Distinta configurabile: dall\'app si produce la configurazione predefinita. Per scegliere le varianti usa il gestionale web.'**
  String get configurableNote;

  /// No description provided for @draftBomNote.
  ///
  /// In it, this message translates to:
  /// **'Distinta in bozza: si produce solo dalla versione rilasciata.'**
  String get draftBomNote;

  /// No description provided for @confirmProduction.
  ///
  /// In it, this message translates to:
  /// **'Conferma la produzione'**
  String get confirmProduction;

  /// No description provided for @confirmProductionMessage.
  ///
  /// In it, this message translates to:
  /// **'I componenti escono dal magazzino e il prodotto entra. Confermi?'**
  String get confirmProductionMessage;

  /// No description provided for @actualCostPerPiece.
  ///
  /// In it, this message translates to:
  /// **'Costo effettivo al pezzo'**
  String get actualCostPerPiece;

  /// No description provided for @materialsUsed.
  ///
  /// In it, this message translates to:
  /// **'Materiali prelevati'**
  String get materialsUsed;

  /// No description provided for @materialsReserved.
  ///
  /// In it, this message translates to:
  /// **'Materiali impegnati'**
  String get materialsReserved;

  /// No description provided for @stockEntryLabel.
  ///
  /// In it, this message translates to:
  /// **'Movimento di magazzino'**
  String get stockEntryLabel;

  /// No description provided for @draftOrderNote.
  ///
  /// In it, this message translates to:
  /// **'È una bozza: i componenti sono impegnati ma il magazzino non è ancora cambiato.'**
  String get draftOrderNote;

  /// No description provided for @reversedNote.
  ///
  /// In it, this message translates to:
  /// **'Produzione stornata: {reason}'**
  String reversedNote(String reason);

  /// No description provided for @itemBom.
  ///
  /// In it, this message translates to:
  /// **'Distinta base'**
  String get itemBom;

  /// No description provided for @productionOf.
  ///
  /// In it, this message translates to:
  /// **'{quantity} di {item}'**
  String productionOf(String quantity, String item);

  /// No description provided for @purchasing.
  ///
  /// In it, this message translates to:
  /// **'Acquisti'**
  String get purchasing;

  /// No description provided for @purchaseOrdersTab.
  ///
  /// In it, this message translates to:
  /// **'Ordini'**
  String get purchaseOrdersTab;

  /// No description provided for @toOrderTab.
  ///
  /// In it, this message translates to:
  /// **'Da ordinare'**
  String get toOrderTab;

  /// No description provided for @suppliersTab.
  ///
  /// In it, this message translates to:
  /// **'Fornitori'**
  String get suppliersTab;

  /// No description provided for @filterOpenOrders.
  ///
  /// In it, this message translates to:
  /// **'Da ricevere'**
  String get filterOpenOrders;

  /// No description provided for @filterLateOrders.
  ///
  /// In it, this message translates to:
  /// **'In ritardo'**
  String get filterLateOrders;

  /// No description provided for @filterDraftOrders.
  ///
  /// In it, this message translates to:
  /// **'Bozze'**
  String get filterDraftOrders;

  /// No description provided for @noPurchaseOrders.
  ///
  /// In it, this message translates to:
  /// **'Nessun ordine'**
  String get noPurchaseOrders;

  /// No description provided for @poStatusDraft.
  ///
  /// In it, this message translates to:
  /// **'Bozza'**
  String get poStatusDraft;

  /// No description provided for @poStatusToReceive.
  ///
  /// In it, this message translates to:
  /// **'Da ricevere'**
  String get poStatusToReceive;

  /// No description provided for @poStatusCompleted.
  ///
  /// In it, this message translates to:
  /// **'Ricevuto'**
  String get poStatusCompleted;

  /// No description provided for @poStatusClosed.
  ///
  /// In it, this message translates to:
  /// **'Chiuso'**
  String get poStatusClosed;

  /// No description provided for @poStatusCancelled.
  ///
  /// In it, this message translates to:
  /// **'Annullato'**
  String get poStatusCancelled;

  /// No description provided for @poLate.
  ///
  /// In it, this message translates to:
  /// **'In ritardo'**
  String get poLate;

  /// No description provided for @receivedPercent.
  ///
  /// In it, this message translates to:
  /// **'{pct} % ricevuto'**
  String receivedPercent(String pct);

  /// No description provided for @deliveryOn.
  ///
  /// In it, this message translates to:
  /// **'consegna {date}'**
  String deliveryOn(String date);

  /// No description provided for @confirmPurchaseOrder.
  ///
  /// In it, this message translates to:
  /// **'Conferma l\'ordine'**
  String get confirmPurchaseOrder;

  /// No description provided for @confirmPurchaseOrderMessage.
  ///
  /// In it, this message translates to:
  /// **'Confermato, l\'ordine fa risultare la merce in arrivo. Confermare?'**
  String get confirmPurchaseOrderMessage;

  /// No description provided for @purchaseOrderConfirmed.
  ///
  /// In it, this message translates to:
  /// **'Ordine {name} confermato'**
  String purchaseOrderConfirmed(String name);

  /// No description provided for @receiveGoodsFromOrder.
  ///
  /// In it, this message translates to:
  /// **'Ricevi merce'**
  String get receiveGoodsFromOrder;

  /// No description provided for @draftPurchaseOrderNote.
  ///
  /// In it, this message translates to:
  /// **'È una bozza: confermala quando mandi l\'ordine al fornitore.'**
  String get draftPurchaseOrderNote;

  /// No description provided for @lateOrderNote.
  ///
  /// In it, this message translates to:
  /// **'La consegna prevista è passata e manca ancora della merce.'**
  String get lateOrderNote;

  /// No description provided for @orderTotal.
  ///
  /// In it, this message translates to:
  /// **'Totale'**
  String get orderTotal;

  /// No description provided for @netTotalLabel.
  ///
  /// In it, this message translates to:
  /// **'Imponibile'**
  String get netTotalLabel;

  /// No description provided for @scheduleDateLabel.
  ///
  /// In it, this message translates to:
  /// **'Consegna prevista'**
  String get scheduleDateLabel;

  /// No description provided for @receivedLabel.
  ///
  /// In it, this message translates to:
  /// **'Ricevuto'**
  String get receivedLabel;

  /// No description provided for @supplierReference.
  ///
  /// In it, this message translates to:
  /// **'Riferimento del fornitore'**
  String get supplierReference;

  /// No description provided for @supplierLabel.
  ///
  /// In it, this message translates to:
  /// **'Fornitore'**
  String get supplierLabel;

  /// No description provided for @orderLines.
  ///
  /// In it, this message translates to:
  /// **'Articoli ordinati'**
  String get orderLines;

  /// No description provided for @receivedOf.
  ///
  /// In it, this message translates to:
  /// **'ricevuti {received} di {qty}'**
  String receivedOf(String received, String qty);

  /// No description provided for @supplierCode.
  ///
  /// In it, this message translates to:
  /// **'cod. fornitore {code}'**
  String supplierCode(String code);

  /// No description provided for @deliveryNoteLabel.
  ///
  /// In it, this message translates to:
  /// **'DDT del fornitore (facoltativo)'**
  String get deliveryNoteLabel;

  /// No description provided for @allArrived.
  ///
  /// In it, this message translates to:
  /// **'Arrivato tutto'**
  String get allArrived;

  /// No description provided for @resetQuantities.
  ///
  /// In it, this message translates to:
  /// **'Azzera e conta'**
  String get resetQuantities;

  /// No description provided for @pendingQty.
  ///
  /// In it, this message translates to:
  /// **'da ricevere {qty}'**
  String pendingQty(String qty);

  /// No description provided for @confirmGoodsReceipt.
  ///
  /// In it, this message translates to:
  /// **'Conferma il ricevimento'**
  String get confirmGoodsReceipt;

  /// No description provided for @confirmGoodsReceiptMessage.
  ///
  /// In it, this message translates to:
  /// **'La merce entra in magazzino al prezzo dell\'ordine. Confermare?'**
  String get confirmGoodsReceiptMessage;

  /// No description provided for @goodsReceived.
  ///
  /// In it, this message translates to:
  /// **'Merce ricevuta: {name}'**
  String goodsReceived(String name);

  /// No description provided for @nothingToReceive.
  ///
  /// In it, this message translates to:
  /// **'Non c\'è niente da ricevere per quest\'ordine.'**
  String get nothingToReceive;

  /// No description provided for @notInOrder.
  ///
  /// In it, this message translates to:
  /// **'{name} non è in quest\'ordine'**
  String notInOrder(String name);

  /// No description provided for @scannedCount.
  ///
  /// In it, this message translates to:
  /// **'{name} · {qty} su {pending}'**
  String scannedCount(String name, String qty, String pending);

  /// No description provided for @receiveHint.
  ///
  /// In it, this message translates to:
  /// **'Lo scanner aggiunge un\'unità della riga a ogni lettura: per contare la merce, prima «Azzera e conta». Lotti e numeri di serie scelti a mano si indicano dal gestionale web.'**
  String get receiveHint;

  /// No description provided for @decrease.
  ///
  /// In it, this message translates to:
  /// **'Diminuisci'**
  String get decrease;

  /// No description provided for @increase.
  ///
  /// In it, this message translates to:
  /// **'Aumenta'**
  String get increase;

  /// No description provided for @ok.
  ///
  /// In it, this message translates to:
  /// **'OK'**
  String get ok;

  /// No description provided for @proposalsEmpty.
  ///
  /// In it, this message translates to:
  /// **'Niente da ordinare: nessun articolo da comprare è sotto il livello di riordino.'**
  String get proposalsEmpty;

  /// No description provided for @noSupplierYet.
  ///
  /// In it, this message translates to:
  /// **'Nessun fornitore abituale: sceglilo dal gestionale web'**
  String get noSupplierYet;

  /// No description provided for @stockNowShort.
  ///
  /// In it, this message translates to:
  /// **'in magazzino {qty}'**
  String stockNowShort(String qty);

  /// No description provided for @missingQty.
  ///
  /// In it, this message translates to:
  /// **'mancano {qty}'**
  String missingQty(String qty);

  /// No description provided for @orderQuantity.
  ///
  /// In it, this message translates to:
  /// **'Quantità da ordinare'**
  String get orderQuantity;

  /// No description provided for @createOrdersButton.
  ///
  /// In it, this message translates to:
  /// **'{count, plural, =0{Scegli cosa ordinare} =1{Crea l\'ordine in bozza (1 articolo)} other{Crea gli ordini in bozza ({count} articoli)}}'**
  String createOrdersButton(int count);

  /// No description provided for @ordersCreated.
  ///
  /// In it, this message translates to:
  /// **'Ordini in bozza creati: {names}'**
  String ordersCreated(String names);

  /// No description provided for @searchSuppliers.
  ///
  /// In it, this message translates to:
  /// **'Cerca un fornitore'**
  String get searchSuppliers;

  /// No description provided for @noSuppliers.
  ///
  /// In it, this message translates to:
  /// **'Nessun fornitore. Si aggiungono dal gestionale web.'**
  String get noSuppliers;

  /// No description provided for @openOrdersCount.
  ///
  /// In it, this message translates to:
  /// **'{count, plural, =1{1 ordine aperto} other{{count} ordini aperti}}'**
  String openOrdersCount(int count);

  /// No description provided for @taxIdLabel.
  ///
  /// In it, this message translates to:
  /// **'P. IVA'**
  String get taxIdLabel;

  /// No description provided for @paymentTermsLabel.
  ///
  /// In it, this message translates to:
  /// **'Pagamento'**
  String get paymentTermsLabel;

  /// No description provided for @leadTimeDays.
  ///
  /// In it, this message translates to:
  /// **'{days, plural, =1{Consegna in 1 giorno} other{Consegna in {days} giorni}}'**
  String leadTimeDays(int days);

  /// No description provided for @contactLabel.
  ///
  /// In it, this message translates to:
  /// **'Referente'**
  String get contactLabel;

  /// No description provided for @supplierItemsTitle.
  ///
  /// In it, this message translates to:
  /// **'Articoli e prezzi'**
  String get supplierItemsTitle;

  /// No description provided for @supplierOrdersTitle.
  ///
  /// In it, this message translates to:
  /// **'Ordini'**
  String get supplierOrdersTitle;

  /// No description provided for @noSupplierItems.
  ///
  /// In it, this message translates to:
  /// **'Nessun articolo con prezzi concordati.'**
  String get noSupplierItems;

  /// No description provided for @lastPaid.
  ///
  /// In it, this message translates to:
  /// **'ultimo pagato {price}'**
  String lastPaid(String price);

  /// No description provided for @missingBatch.
  ///
  /// In it, this message translates to:
  /// **'Manca il lotto di {name}'**
  String missingBatch(String name);

  /// No description provided for @serialsOnWeb.
  ///
  /// In it, this message translates to:
  /// **'Ha numeri di serie da scrivere: ricevilo dal gestionale web.'**
  String get serialsOnWeb;

  /// No description provided for @selling.
  ///
  /// In it, this message translates to:
  /// **'Vendite'**
  String get selling;

  /// No description provided for @salesOrdersTab.
  ///
  /// In it, this message translates to:
  /// **'Ordini'**
  String get salesOrdersTab;

  /// No description provided for @deliveryNotesTab.
  ///
  /// In it, this message translates to:
  /// **'DDT'**
  String get deliveryNotesTab;

  /// No description provided for @customersTab.
  ///
  /// In it, this message translates to:
  /// **'Clienti'**
  String get customersTab;

  /// No description provided for @filterToDeliver.
  ///
  /// In it, this message translates to:
  /// **'Da consegnare'**
  String get filterToDeliver;

  /// No description provided for @noSalesOrders.
  ///
  /// In it, this message translates to:
  /// **'Nessun ordine dei clienti'**
  String get noSalesOrders;

  /// No description provided for @soStatusDraft.
  ///
  /// In it, this message translates to:
  /// **'Bozza'**
  String get soStatusDraft;

  /// No description provided for @soStatusToDeliver.
  ///
  /// In it, this message translates to:
  /// **'Da consegnare'**
  String get soStatusToDeliver;

  /// No description provided for @soStatusToDeliverBilled.
  ///
  /// In it, this message translates to:
  /// **'Da consegnare (fatturato)'**
  String get soStatusToDeliverBilled;

  /// No description provided for @soStatusToBill.
  ///
  /// In it, this message translates to:
  /// **'Da fatturare'**
  String get soStatusToBill;

  /// No description provided for @soStatusCompleted.
  ///
  /// In it, this message translates to:
  /// **'Evaso'**
  String get soStatusCompleted;

  /// No description provided for @soStatusClosed.
  ///
  /// In it, this message translates to:
  /// **'Chiuso'**
  String get soStatusClosed;

  /// No description provided for @soStatusCancelled.
  ///
  /// In it, this message translates to:
  /// **'Annullato'**
  String get soStatusCancelled;

  /// No description provided for @dnStatusDraft.
  ///
  /// In it, this message translates to:
  /// **'Bozza'**
  String get dnStatusDraft;

  /// No description provided for @dnStatusToBill.
  ///
  /// In it, this message translates to:
  /// **'Da fatturare'**
  String get dnStatusToBill;

  /// No description provided for @dnStatusCompleted.
  ///
  /// In it, this message translates to:
  /// **'Fatturato'**
  String get dnStatusCompleted;

  /// No description provided for @dnStatusCancelled.
  ///
  /// In it, this message translates to:
  /// **'Annullato'**
  String get dnStatusCancelled;

  /// No description provided for @dnFilterReturns.
  ///
  /// In it, this message translates to:
  /// **'Resi'**
  String get dnFilterReturns;

  /// No description provided for @noDeliveryNotes.
  ///
  /// In it, this message translates to:
  /// **'Nessun DDT'**
  String get noDeliveryNotes;

  /// No description provided for @deliveredPercent.
  ///
  /// In it, this message translates to:
  /// **'consegnato {percent} %'**
  String deliveredPercent(String percent);

  /// No description provided for @returnBadge.
  ///
  /// In it, this message translates to:
  /// **'reso'**
  String get returnBadge;

  /// No description provided for @packagesCount.
  ///
  /// In it, this message translates to:
  /// **'{count, plural, =1{1 collo} other{{count} colli}}'**
  String packagesCount(int count);

  /// No description provided for @searchCustomers.
  ///
  /// In it, this message translates to:
  /// **'Cerca cliente, partita IVA, città'**
  String get searchCustomers;

  /// No description provided for @noCustomers.
  ///
  /// In it, this message translates to:
  /// **'Nessun cliente. Si aggiungono dal gestionale web.'**
  String get noCustomers;

  /// No description provided for @toDeliverCount.
  ///
  /// In it, this message translates to:
  /// **'{count} da consegnare'**
  String toDeliverCount(int count);

  /// No description provided for @confirmSalesOrder.
  ///
  /// In it, this message translates to:
  /// **'Conferma l\'ordine'**
  String get confirmSalesOrder;

  /// No description provided for @confirmSalesOrderMessage.
  ///
  /// In it, this message translates to:
  /// **'Confermato, l\'ordine impegna la merce per il cliente: la disponibilità la toglie già.'**
  String get confirmSalesOrderMessage;

  /// No description provided for @salesOrderConfirmed.
  ///
  /// In it, this message translates to:
  /// **'Ordine {name} confermato'**
  String salesOrderConfirmed(String name);

  /// No description provided for @shipGoods.
  ///
  /// In it, this message translates to:
  /// **'Prepara e spedisci'**
  String get shipGoods;

  /// No description provided for @customerLabel.
  ///
  /// In it, this message translates to:
  /// **'Cliente'**
  String get customerLabel;

  /// No description provided for @draftSalesOrderNote.
  ///
  /// In it, this message translates to:
  /// **'È una bozza: confermala quando il cliente conferma l\'ordine.'**
  String get draftSalesOrderNote;

  /// No description provided for @lateSalesOrderNote.
  ///
  /// In it, this message translates to:
  /// **'La data di consegna è passata: il cliente aspetta la merce.'**
  String get lateSalesOrderNote;

  /// No description provided for @requestedDelivery.
  ///
  /// In it, this message translates to:
  /// **'Consegna richiesta'**
  String get requestedDelivery;

  /// No description provided for @deliveredLabel.
  ///
  /// In it, this message translates to:
  /// **'Consegnato'**
  String get deliveredLabel;

  /// No description provided for @customerReference.
  ///
  /// In it, this message translates to:
  /// **'Vostro riferimento'**
  String get customerReference;

  /// No description provided for @deliveredOf.
  ///
  /// In it, this message translates to:
  /// **'consegnati {delivered} di {qty}'**
  String deliveredOf(String delivered, String qty);

  /// No description provided for @sellingOnWeb.
  ///
  /// In it, this message translates to:
  /// **'Offerte, fatture e incassi si gestiscono dal gestionale web.'**
  String get sellingOnWeb;

  /// No description provided for @alreadyPicked.
  ///
  /// In it, this message translates to:
  /// **'{name}: già prelevato tutto quello che manca'**
  String alreadyPicked(String name);

  /// No description provided for @confirmShipment.
  ///
  /// In it, this message translates to:
  /// **'Emetti il DDT'**
  String get confirmShipment;

  /// No description provided for @confirmShipmentMessage.
  ///
  /// In it, this message translates to:
  /// **'Il DDT prende il numero e la merce esce dal magazzino. Escono per primi i lotti che scadono prima.'**
  String get confirmShipmentMessage;

  /// No description provided for @goodsShipped.
  ///
  /// In it, this message translates to:
  /// **'DDT {name} emesso'**
  String goodsShipped(String name);

  /// No description provided for @nothingToShip.
  ///
  /// In it, this message translates to:
  /// **'Niente da consegnare per quest\'ordine.'**
  String get nothingToShip;

  /// No description provided for @serialsShipOnWeb.
  ///
  /// In it, this message translates to:
  /// **'{name} ha numeri di serie da indicare: spediscilo dal gestionale web.'**
  String serialsShipOnWeb(String name);

  /// No description provided for @allToShip.
  ///
  /// In it, this message translates to:
  /// **'Tutto quello che manca'**
  String get allToShip;

  /// No description provided for @pendingToDeliver.
  ///
  /// In it, this message translates to:
  /// **'da consegnare {qty}'**
  String pendingToDeliver(String qty);

  /// No description provided for @transportSection.
  ///
  /// In it, this message translates to:
  /// **'Trasporto'**
  String get transportSection;

  /// No description provided for @transportByLabel.
  ///
  /// In it, this message translates to:
  /// **'Trasporto a cura del'**
  String get transportByLabel;

  /// No description provided for @transportBySender.
  ///
  /// In it, this message translates to:
  /// **'Mittente'**
  String get transportBySender;

  /// No description provided for @transportByRecipient.
  ///
  /// In it, this message translates to:
  /// **'Destinatario'**
  String get transportByRecipient;

  /// No description provided for @transportByCarrier.
  ///
  /// In it, this message translates to:
  /// **'Vettore'**
  String get transportByCarrier;

  /// No description provided for @carrierLabel.
  ///
  /// In it, this message translates to:
  /// **'Vettore'**
  String get carrierLabel;

  /// No description provided for @packagesLabel.
  ///
  /// In it, this message translates to:
  /// **'Colli'**
  String get packagesLabel;

  /// No description provided for @grossWeightLabel.
  ///
  /// In it, this message translates to:
  /// **'Peso lordo (kg)'**
  String get grossWeightLabel;

  /// No description provided for @goodsAppearanceLabel.
  ///
  /// In it, this message translates to:
  /// **'Aspetto dei beni'**
  String get goodsAppearanceLabel;

  /// No description provided for @goodsAppearanceHint.
  ///
  /// In it, this message translates to:
  /// **'es. scatole, buste'**
  String get goodsAppearanceHint;

  /// No description provided for @shipHint.
  ///
  /// In it, this message translates to:
  /// **'Se la giacenza non basta, la quantità proposta si ferma a quella disponibile. Stampa, resi e fattura sono nel gestionale web.'**
  String get shipHint;

  /// No description provided for @deliveryNoteOnWeb.
  ///
  /// In it, this message translates to:
  /// **'Stampa, reso del cliente e fattura si fanno dal gestionale web.'**
  String get deliveryNoteOnWeb;

  /// No description provided for @deliveryNoteNumber.
  ///
  /// In it, this message translates to:
  /// **'DDT n. {name}'**
  String deliveryNoteNumber(String name);

  /// No description provided for @deliveryNoteDraft.
  ///
  /// In it, this message translates to:
  /// **'DDT in bozza'**
  String get deliveryNoteDraft;

  /// No description provided for @returnOf.
  ///
  /// In it, this message translates to:
  /// **'reso del {name}'**
  String returnOf(String name);

  /// No description provided for @transportReasonLabel.
  ///
  /// In it, this message translates to:
  /// **'Causale'**
  String get transportReasonLabel;

  /// No description provided for @shippedGoods.
  ///
  /// In it, this message translates to:
  /// **'Merce spedita'**
  String get shippedGoods;

  /// No description provided for @batchesUsed.
  ///
  /// In it, this message translates to:
  /// **'lotti {batches}'**
  String batchesUsed(String batches);

  /// No description provided for @returnedQty.
  ///
  /// In it, this message translates to:
  /// **'reso {qty}'**
  String returnedQty(String qty);

  /// No description provided for @stockEntryRef.
  ///
  /// In it, this message translates to:
  /// **'Movimento di magazzino {name}'**
  String stockEntryRef(String name);

  /// No description provided for @vatNumber.
  ///
  /// In it, this message translates to:
  /// **'P. IVA {value}'**
  String vatNumber(String value);

  /// No description provided for @fiscalCodeShort.
  ///
  /// In it, this message translates to:
  /// **'C.F. {value}'**
  String fiscalCodeShort(String value);

  /// No description provided for @discountLabel.
  ///
  /// In it, this message translates to:
  /// **'Sconto'**
  String get discountLabel;

  /// No description provided for @priceListLabel.
  ///
  /// In it, this message translates to:
  /// **'Listino'**
  String get priceListLabel;

  /// No description provided for @sdiCodeLabel.
  ///
  /// In it, this message translates to:
  /// **'Codice SDI'**
  String get sdiCodeLabel;

  /// No description provided for @phoneLabel.
  ///
  /// In it, this message translates to:
  /// **'Telefono'**
  String get phoneLabel;

  /// No description provided for @pecLabel.
  ///
  /// In it, this message translates to:
  /// **'PEC'**
  String get pecLabel;

  /// No description provided for @contactPersonLabel.
  ///
  /// In it, this message translates to:
  /// **'Referente'**
  String get contactPersonLabel;

  /// No description provided for @customerOrders.
  ///
  /// In it, this message translates to:
  /// **'Ordini'**
  String get customerOrders;

  /// No description provided for @recentDeliveryNotes.
  ///
  /// In it, this message translates to:
  /// **'Ultimi DDT'**
  String get recentDeliveryNotes;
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
