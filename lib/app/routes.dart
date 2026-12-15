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
}
