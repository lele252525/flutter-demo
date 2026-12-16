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
