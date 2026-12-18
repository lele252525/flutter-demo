/// Tutti i percorsi dell'app in un solo posto (niente stringhe sparse nel codice).
abstract final class Routes {
  // Onboarding (comune)
  static const welcome = '/welcome';
  static const scanQr = '/welcome/scan';
  static const login = '/login';
  static const selectTenant = '/tenants';

  // Area cliente
  static const shopCatalog = '/shop/catalog';
  static const shopPromotions = '/shop/promotions';
  static const shopProfile = '/shop/profile';

  // Area commerciante
  static const manageCatalog = '/manage/catalog';
  static const managePromotions = '/manage/promotions';
  static const manageStore = '/manage/store'; // solo titolare
  static const manageStaff = '/manage/store/staff'; // solo titolare
  static const manageProfile = '/manage/profile';

  // Magazzino (titolare e staff)
  static const manageStock = '/manage/stock';
  static const manageReceipt = '/manage/stock/receipt';

  /// Scheda di un articolo: /manage/stock/item/CODICE
  static String stockItem(String code) => '$manageStock/item/${Uri.encodeComponent(code)}';

  // Produzione (dentro il magazzino)
  static const manageProduction = '/manage/stock/production';

  /// Scheda di una distinta: /manage/stock/production/bom/BOM-X-001
  static String bom(String name) => '$manageProduction/bom/${Uri.encodeComponent(name)}';

  /// Scheda di un ordine di produzione: /manage/stock/production/order/MFG-WO-2026-00001
  static String workOrder(String name) => '$manageProduction/order/${Uri.encodeComponent(name)}';

  // Acquisti (dentro il magazzino)
  static const managePurchasing = '/manage/stock/purchasing';

  /// Scheda di un ordine al fornitore: /manage/stock/purchasing/order/PUR-ORD-2026-00001
  static String purchaseOrder(String name) => '$managePurchasing/order/${Uri.encodeComponent(name)}';

  /// Ricevimento della merce di un ordine.
  static String receiveOrder(String name) => '${purchaseOrder(name)}/receive';

  /// Scheda di un fornitore: /manage/stock/purchasing/supplier/FOR-00001
  static String supplier(String name) => '$managePurchasing/supplier/${Uri.encodeComponent(name)}';

  // Vendite (dentro il magazzino)
  static const manageSelling = '/manage/stock/selling';

  /// Scheda di un ordine del cliente: /manage/stock/selling/order/SAL-ORD-2026-00001
  static String salesOrder(String name) => '$manageSelling/order/${Uri.encodeComponent(name)}';

  /// Preparazione e spedizione della merce di un ordine (DDT).
  static String shipOrder(String name) => '${salesOrder(name)}/ship';

  /// Scheda di un DDT: /manage/stock/selling/ddt/DDT-2026-00001
  static String deliveryNote(String name) => '$manageSelling/ddt/${Uri.encodeComponent(name)}';

  /// Scheda di un cliente: /manage/stock/selling/customer/CLI-00001
  static String customer(String name) => '$manageSelling/customer/${Uri.encodeComponent(name)}';

  /// Carico che parte già con un articolo: /manage/stock/receipt?item=CODICE
  static String receiptFor(String code) => Uri(path: manageReceipt, queryParameters: {'item': code}).toString();
}
