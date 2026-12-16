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

  /// Carico che parte già con un articolo: /manage/stock/receipt?item=CODICE
  static String receiptFor(String code) => Uri(path: manageReceipt, queryParameters: {'item': code}).toString();
}
