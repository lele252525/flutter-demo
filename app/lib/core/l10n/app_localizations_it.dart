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

  @override
  String get filterAll => 'Tutti';

  @override
  String get filterBelowReorder => 'Sottoscorta';

  @override
  String get filterExpiring => 'In scadenza';

  @override
  String get filterTemplates => 'Modelli';

  @override
  String get belowReorder => 'Sottoscorta';

  @override
  String get templateBadge => 'Modello';

  @override
  String get batchBadge => 'Lotti';

  @override
  String get serialBadge => 'Seriali';

  @override
  String variantCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count varianti',
      one: '1 variante',
    );
    return '$_temp0';
  }

  @override
  String variantOf(String name) {
    return 'Variante di $name';
  }

  @override
  String get batchTracked => 'A lotti';

  @override
  String get withExpiry => 'Con scadenza';

  @override
  String get serialTracked => 'Con numeri di serie';

  @override
  String get itemBatches => 'Lotti in magazzino';

  @override
  String get noBatches => 'Nessun lotto con merce';

  @override
  String itemSerials(int count) {
    return 'Numeri di serie in magazzino ($count)';
  }

  @override
  String get itemVariants => 'Varianti';

  @override
  String get noVariants =>
      'Il modello non ha ancora varianti: si creano nel gestionale web.';

  @override
  String expiresOn(String date) {
    return 'Scade il $date';
  }

  @override
  String expiresIn(int days) {
    String _temp0 = intl.Intl.pluralLogic(
      days,
      locale: localeName,
      other: 'fra $days giorni',
      one: 'scade domani',
      zero: 'scade oggi',
    );
    return '$_temp0';
  }

  @override
  String expiredAgo(int days) {
    String _temp0 = intl.Intl.pluralLogic(
      days,
      locale: localeName,
      other: 'scaduto da $days giorni',
      one: 'scaduto ieri',
    );
    return '$_temp0';
  }

  @override
  String get noExpiry => 'Senza scadenza';

  @override
  String projectedStock(String qty) {
    return 'Previsto $qty';
  }

  @override
  String reorderBelow(String qty) {
    return 'riordino sotto $qty';
  }

  @override
  String get noExpiringBatches => 'Nessun lotto in scadenza. Bene così!';

  @override
  String get noBelowReorder => 'Nessun articolo da riordinare.';

  @override
  String get batchLabel => 'Lotto';

  @override
  String get batchAutoHint => 'Vuoto = lotto automatico';

  @override
  String get batchRequiredHint => 'Codice del lotto';

  @override
  String get expiryDate => 'Scadenza';

  @override
  String get chooseExpiry => 'Scegli la scadenza';

  @override
  String get serialNumbers => 'Numeri di serie';

  @override
  String serialsOfQty(int count, int qty) {
    return '$count di $qty';
  }

  @override
  String get serialsAutoHint => 'Vuoti: si numerano da soli';

  @override
  String get scanSerials => 'Leggi i numeri di serie';

  @override
  String get typeSerial => 'Scrivi un numero di serie';

  @override
  String get add => 'Aggiungi';

  @override
  String serialAdded(String serial) {
    return 'Aggiunto il numero $serial';
  }

  @override
  String serialDuplicate(String serial) {
    return '$serial c\'è già';
  }

  @override
  String removeSerial(String serial) {
    return 'Togli $serial';
  }

  @override
  String get chooseVariant => 'Scegli la variante';

  @override
  String get production => 'Produzione';

  @override
  String get bomsTab => 'Distinte base';

  @override
  String get workOrdersTab => 'Ordini di produzione';

  @override
  String get noBoms => 'Nessuna distinta base. Si creano nel gestionale web.';

  @override
  String get noWorkOrders => 'Nessun ordine di produzione.';

  @override
  String get bomStatusDraft => 'Bozza';

  @override
  String get bomStatusReleased => 'Rilasciata';

  @override
  String get bomStatusObsolete => 'Obsoleta';

  @override
  String get woStatusDraft => 'Bozza';

  @override
  String get woStatusCompleted => 'Prodotto';

  @override
  String get woStatusReversed => 'Stornato';

  @override
  String bomVersion(int version) {
    return 'versione $version';
  }

  @override
  String componentCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count componenti',
      one: '1 componente',
    );
    return '$_temp0';
  }

  @override
  String get configurableBadge => 'Configurabile';

  @override
  String get standardCostPerPiece => 'Costo standard al pezzo';

  @override
  String get materialsLabel => 'Materiali';

  @override
  String get labourLabel => 'Lavorazioni';

  @override
  String get timePerPiece => 'Tempo al pezzo';

  @override
  String minutesShort(String minutes) {
    return '$minutes min';
  }

  @override
  String bomComponents(String quantity) {
    return 'Componenti per $quantity';
  }

  @override
  String get bomOperations => 'Fasi di lavoro';

  @override
  String get optionalComponent => 'facoltativo';

  @override
  String alternativeComponent(String group) {
    return 'alternativa $group';
  }

  @override
  String scrapPercent(String percent) {
    return 'scarto $percent %';
  }

  @override
  String get costsByCategory => 'Materiali per categoria';

  @override
  String get produce => 'Produci';

  @override
  String get quantityToProduce => 'Quantità da produrre';

  @override
  String get requirementsTitle => 'Cosa serve';

  @override
  String requirementLine(String needed, String stock) {
    return 'serve $needed · ce ne sono $stock';
  }

  @override
  String reservedLine(String quantity) {
    return '$quantity già impegnati';
  }

  @override
  String shortageLine(String quantity) {
    return 'mancano $quantity';
  }

  @override
  String get allAvailable => 'C\'è tutto: si può produrre.';

  @override
  String get somethingMissing =>
      'Manca qualcosa: guarda i componenti in rosso.';

  @override
  String get produceNow => 'Produci adesso';

  @override
  String get saveAsDraft => 'Crea in bozza';

  @override
  String productionRecorded(String number) {
    return 'Produzione registrata: $number';
  }

  @override
  String draftOrderCreated(String number) {
    return 'Ordine $number in bozza: i componenti sono impegnati';
  }

  @override
  String get configurableNote =>
      'Distinta configurabile: dall\'app si produce la configurazione predefinita. Per scegliere le varianti usa il gestionale web.';

  @override
  String get draftBomNote =>
      'Distinta in bozza: si produce solo dalla versione rilasciata.';

  @override
  String get confirmProduction => 'Conferma la produzione';

  @override
  String get confirmProductionMessage =>
      'I componenti escono dal magazzino e il prodotto entra. Confermi?';

  @override
  String get actualCostPerPiece => 'Costo effettivo al pezzo';

  @override
  String get materialsUsed => 'Materiali prelevati';

  @override
  String get materialsReserved => 'Materiali impegnati';

  @override
  String get stockEntryLabel => 'Movimento di magazzino';

  @override
  String get draftOrderNote =>
      'È una bozza: i componenti sono impegnati ma il magazzino non è ancora cambiato.';

  @override
  String reversedNote(String reason) {
    return 'Produzione stornata: $reason';
  }

  @override
  String get itemBom => 'Distinta base';

  @override
  String productionOf(String quantity, String item) {
    return '$quantity di $item';
  }

  @override
  String get purchasing => 'Acquisti';

  @override
  String get purchaseOrdersTab => 'Ordini';

  @override
  String get toOrderTab => 'Da ordinare';

  @override
  String get suppliersTab => 'Fornitori';

  @override
  String get filterOpenOrders => 'Da ricevere';

  @override
  String get filterLateOrders => 'In ritardo';

  @override
  String get filterDraftOrders => 'Bozze';

  @override
  String get noPurchaseOrders => 'Nessun ordine';

  @override
  String get poStatusDraft => 'Bozza';

  @override
  String get poStatusToReceive => 'Da ricevere';

  @override
  String get poStatusCompleted => 'Ricevuto';

  @override
  String get poStatusClosed => 'Chiuso';

  @override
  String get poStatusCancelled => 'Annullato';

  @override
  String get poLate => 'In ritardo';

  @override
  String receivedPercent(String pct) {
    return '$pct % ricevuto';
  }

  @override
  String deliveryOn(String date) {
    return 'consegna $date';
  }

  @override
  String get confirmPurchaseOrder => 'Conferma l\'ordine';

  @override
  String get confirmPurchaseOrderMessage =>
      'Confermato, l\'ordine fa risultare la merce in arrivo. Confermare?';

  @override
  String purchaseOrderConfirmed(String name) {
    return 'Ordine $name confermato';
  }

  @override
  String get receiveGoodsFromOrder => 'Ricevi merce';

  @override
  String get draftPurchaseOrderNote =>
      'È una bozza: confermala quando mandi l\'ordine al fornitore.';

  @override
  String get lateOrderNote =>
      'La consegna prevista è passata e manca ancora della merce.';

  @override
  String get orderTotal => 'Totale';

  @override
  String get netTotalLabel => 'Imponibile';

  @override
  String get scheduleDateLabel => 'Consegna prevista';

  @override
  String get receivedLabel => 'Ricevuto';

  @override
  String get supplierReference => 'Riferimento del fornitore';

  @override
  String get supplierLabel => 'Fornitore';

  @override
  String get orderLines => 'Articoli ordinati';

  @override
  String receivedOf(String received, String qty) {
    return 'ricevuti $received di $qty';
  }

  @override
  String supplierCode(String code) {
    return 'cod. fornitore $code';
  }

  @override
  String get deliveryNoteLabel => 'DDT del fornitore (facoltativo)';

  @override
  String get allArrived => 'Arrivato tutto';

  @override
  String get resetQuantities => 'Azzera e conta';

  @override
  String pendingQty(String qty) {
    return 'da ricevere $qty';
  }

  @override
  String get confirmGoodsReceipt => 'Conferma il ricevimento';

  @override
  String get confirmGoodsReceiptMessage =>
      'La merce entra in magazzino al prezzo dell\'ordine. Confermare?';

  @override
  String goodsReceived(String name) {
    return 'Merce ricevuta: $name';
  }

  @override
  String get nothingToReceive =>
      'Non c\'è niente da ricevere per quest\'ordine.';

  @override
  String notInOrder(String name) {
    return '$name non è in quest\'ordine';
  }

  @override
  String scannedCount(String name, String qty, String pending) {
    return '$name · $qty su $pending';
  }

  @override
  String get receiveHint =>
      'Lo scanner aggiunge un\'unità della riga a ogni lettura: per contare la merce, prima «Azzera e conta». Lotti e numeri di serie scelti a mano si indicano dal gestionale web.';

  @override
  String get decrease => 'Diminuisci';

  @override
  String get increase => 'Aumenta';

  @override
  String get ok => 'OK';

  @override
  String get proposalsEmpty =>
      'Niente da ordinare: nessun articolo da comprare è sotto il livello di riordino.';

  @override
  String get noSupplierYet =>
      'Nessun fornitore abituale: sceglilo dal gestionale web';

  @override
  String stockNowShort(String qty) {
    return 'in magazzino $qty';
  }

  @override
  String missingQty(String qty) {
    return 'mancano $qty';
  }

  @override
  String get orderQuantity => 'Quantità da ordinare';

  @override
  String createOrdersButton(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Crea gli ordini in bozza ($count articoli)',
      one: 'Crea l\'ordine in bozza (1 articolo)',
      zero: 'Scegli cosa ordinare',
    );
    return '$_temp0';
  }

  @override
  String ordersCreated(String names) {
    return 'Ordini in bozza creati: $names';
  }

  @override
  String get searchSuppliers => 'Cerca un fornitore';

  @override
  String get noSuppliers =>
      'Nessun fornitore. Si aggiungono dal gestionale web.';

  @override
  String openOrdersCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count ordini aperti',
      one: '1 ordine aperto',
    );
    return '$_temp0';
  }

  @override
  String get taxIdLabel => 'P. IVA';

  @override
  String get paymentTermsLabel => 'Pagamento';

  @override
  String leadTimeDays(int days) {
    String _temp0 = intl.Intl.pluralLogic(
      days,
      locale: localeName,
      other: 'Consegna in $days giorni',
      one: 'Consegna in 1 giorno',
    );
    return '$_temp0';
  }

  @override
  String get contactLabel => 'Referente';

  @override
  String get supplierItemsTitle => 'Articoli e prezzi';

  @override
  String get supplierOrdersTitle => 'Ordini';

  @override
  String get noSupplierItems => 'Nessun articolo con prezzi concordati.';

  @override
  String lastPaid(String price) {
    return 'ultimo pagato $price';
  }

  @override
  String missingBatch(String name) {
    return 'Manca il lotto di $name';
  }

  @override
  String get serialsOnWeb =>
      'Ha numeri di serie da scrivere: ricevilo dal gestionale web.';

  @override
  String get selling => 'Vendite';

  @override
  String get salesOrdersTab => 'Ordini';

  @override
  String get deliveryNotesTab => 'DDT';

  @override
  String get customersTab => 'Clienti';

  @override
  String get filterToDeliver => 'Da consegnare';

  @override
  String get noSalesOrders => 'Nessun ordine dei clienti';

  @override
  String get soStatusDraft => 'Bozza';

  @override
  String get soStatusToDeliver => 'Da consegnare';

  @override
  String get soStatusToDeliverBilled => 'Da consegnare (fatturato)';

  @override
  String get soStatusToBill => 'Da fatturare';

  @override
  String get soStatusCompleted => 'Evaso';

  @override
  String get soStatusClosed => 'Chiuso';

  @override
  String get soStatusCancelled => 'Annullato';

  @override
  String get dnStatusDraft => 'Bozza';

  @override
  String get dnStatusToBill => 'Da fatturare';

  @override
  String get dnStatusCompleted => 'Fatturato';

  @override
  String get dnStatusCancelled => 'Annullato';

  @override
  String get dnFilterReturns => 'Resi';

  @override
  String get noDeliveryNotes => 'Nessun DDT';

  @override
  String deliveredPercent(String percent) {
    return 'consegnato $percent %';
  }

  @override
  String get returnBadge => 'reso';

  @override
  String packagesCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count colli',
      one: '1 collo',
    );
    return '$_temp0';
  }

  @override
  String get searchCustomers => 'Cerca cliente, partita IVA, città';

  @override
  String get noCustomers => 'Nessun cliente. Si aggiungono dal gestionale web.';

  @override
  String toDeliverCount(int count) {
    return '$count da consegnare';
  }

  @override
  String get confirmSalesOrder => 'Conferma l\'ordine';

  @override
  String get confirmSalesOrderMessage =>
      'Confermato, l\'ordine impegna la merce per il cliente: la disponibilità la toglie già.';

  @override
  String salesOrderConfirmed(String name) {
    return 'Ordine $name confermato';
  }

  @override
  String get shipGoods => 'Prepara e spedisci';

  @override
  String get customerLabel => 'Cliente';

  @override
  String get draftSalesOrderNote =>
      'È una bozza: confermala quando il cliente conferma l\'ordine.';

  @override
  String get lateSalesOrderNote =>
      'La data di consegna è passata: il cliente aspetta la merce.';

  @override
  String get requestedDelivery => 'Consegna richiesta';

  @override
  String get deliveredLabel => 'Consegnato';

  @override
  String get customerReference => 'Vostro riferimento';

  @override
  String deliveredOf(String delivered, String qty) {
    return 'consegnati $delivered di $qty';
  }

  @override
  String get sellingOnWeb =>
      'Offerte, fatture e incassi si gestiscono dal gestionale web.';

  @override
  String alreadyPicked(String name) {
    return '$name: già prelevato tutto quello che manca';
  }

  @override
  String get confirmShipment => 'Emetti il DDT';

  @override
  String get confirmShipmentMessage =>
      'Il DDT prende il numero e la merce esce dal magazzino. Escono per primi i lotti che scadono prima.';

  @override
  String goodsShipped(String name) {
    return 'DDT $name emesso';
  }

  @override
  String get nothingToShip => 'Niente da consegnare per quest\'ordine.';

  @override
  String serialsShipOnWeb(String name) {
    return '$name ha numeri di serie da indicare: spediscilo dal gestionale web.';
  }

  @override
  String get allToShip => 'Tutto quello che manca';

  @override
  String pendingToDeliver(String qty) {
    return 'da consegnare $qty';
  }

  @override
  String get transportSection => 'Trasporto';

  @override
  String get transportByLabel => 'Trasporto a cura del';

  @override
  String get transportBySender => 'Mittente';

  @override
  String get transportByRecipient => 'Destinatario';

  @override
  String get transportByCarrier => 'Vettore';

  @override
  String get carrierLabel => 'Vettore';

  @override
  String get packagesLabel => 'Colli';

  @override
  String get grossWeightLabel => 'Peso lordo (kg)';

  @override
  String get goodsAppearanceLabel => 'Aspetto dei beni';

  @override
  String get goodsAppearanceHint => 'es. scatole, buste';

  @override
  String get shipHint =>
      'Se la giacenza non basta, la quantità proposta si ferma a quella disponibile. Stampa, resi e fattura sono nel gestionale web.';

  @override
  String get deliveryNoteOnWeb =>
      'Stampa, reso del cliente e fattura si fanno dal gestionale web.';

  @override
  String deliveryNoteNumber(String name) {
    return 'DDT n. $name';
  }

  @override
  String get deliveryNoteDraft => 'DDT in bozza';

  @override
  String returnOf(String name) {
    return 'reso del $name';
  }

  @override
  String get transportReasonLabel => 'Causale';

  @override
  String get shippedGoods => 'Merce spedita';

  @override
  String batchesUsed(String batches) {
    return 'lotti $batches';
  }

  @override
  String returnedQty(String qty) {
    return 'reso $qty';
  }

  @override
  String stockEntryRef(String name) {
    return 'Movimento di magazzino $name';
  }

  @override
  String vatNumber(String value) {
    return 'P. IVA $value';
  }

  @override
  String fiscalCodeShort(String value) {
    return 'C.F. $value';
  }

  @override
  String get discountLabel => 'Sconto';

  @override
  String get priceListLabel => 'Listino';

  @override
  String get sdiCodeLabel => 'Codice SDI';

  @override
  String get phoneLabel => 'Telefono';

  @override
  String get pecLabel => 'PEC';

  @override
  String get contactPersonLabel => 'Referente';

  @override
  String get customerOrders => 'Ordini';

  @override
  String get recentDeliveryNotes => 'Ultimi DDT';
}
