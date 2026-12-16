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

  @override
  String get navStock => 'Magazzino';

  @override
  String get stockSearchHint => 'Cerca per nome, codice o codice a barre';

  @override
  String get scanBarcode => 'Leggi codice a barre';

  @override
  String get noItems => 'Nessun articolo';

  @override
  String get outOfStock => 'Esaurito';

  @override
  String get service => 'Servizio';

  @override
  String get receiveGoods => 'Carica merce';

  @override
  String barcodeNotFound(String code) {
    return 'Nessun articolo con il codice $code';
  }

  @override
  String get itemStock => 'Giacenza';

  @override
  String get itemPrices => 'Prezzi';

  @override
  String get itemBarcodes => 'Codici a barre';

  @override
  String get itemPacks => 'Confezioni';

  @override
  String packContains(String pack, String qty, String unit) {
    return '1 $pack = $qty $unit';
  }

  @override
  String get recentMovements => 'Ultimi movimenti';

  @override
  String get noMovements => 'Ancora nessun movimento';

  @override
  String get stocktake => 'Inventario';

  @override
  String balanceAfter(String qty) {
    return 'saldo $qty';
  }

  @override
  String get unitCost => 'Costo unitario';

  @override
  String get stockValue => 'Valore';

  @override
  String get sellingPrice => 'Prezzo di vendita';

  @override
  String get purchaseCost => 'Costo d\'acquisto';

  @override
  String get noStock => 'Nessuna merce in magazzino';

  @override
  String get receiptTitle => 'Carico merce';

  @override
  String get receiptWarehouse => 'Magazzino';

  @override
  String get receiptEmpty =>
      'Leggi i codici a barre con la fotocamera o cerca gli articoli: compaiono qui sotto.';

  @override
  String get searchItem => 'Cerca articolo';

  @override
  String get quantity => 'Quantità';

  @override
  String get unit => 'Unità';

  @override
  String get unitCostOptional => 'Costo unitario (€)';

  @override
  String get costAuto => 'automatico';

  @override
  String get receiptNotes => 'Note';

  @override
  String confirmReceipt(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Conferma carico ($count righe)',
      one: 'Conferma carico (1 riga)',
    );
    return '$_temp0';
  }

  @override
  String receiptDone(String number) {
    return 'Carico $number registrato';
  }

  @override
  String get removeLine => 'Togli la riga';

  @override
  String get scannerTitle => 'Leggi il codice';

  @override
  String get scannerHint => 'Inquadra il codice a barre';

  @override
  String get typeCode => 'Oppure scrivi il codice';

  @override
  String get use => 'Usa';

  @override
  String get cameraUnavailable =>
      'Fotocamera non disponibile: scrivi il codice qui sotto.';

  @override
  String scannedAdded(String name) {
    return 'Aggiunto: $name';
  }

  @override
  String get done => 'Fatto';

  @override
  String get discardReceiptTitle => 'Uscire senza registrare?';

  @override
  String get discardReceiptMessage =>
      'Il carico non è stato confermato: le righe andranno perse.';

  @override
  String get discard => 'Esci';

  @override
  String get cancel => 'Annulla';

  @override
  String get totalStock => 'In magazzino';

  @override
  String get torch => 'Torcia';

  @override
  String get scanShort => 'Leggi codice';
}
