import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/buying.dart';
import 'package:app_negozi/data/repositories/fake/fake_buying_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/http/http_buying_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Contratto per gli acquisti del gestionale: fornitori, ordini, ricevimento merce e
/// proposte d'ordine (≈ un'interfaccia DAO in Java). Fatture e pagamenti si fanno dal
/// gestionale web.
abstract interface class BuyingRepository {
  /// Fornitori attivi; [query] cerca in nome, codice, partita IVA e città.
  Future<List<SupplierSummary>> suppliers({String? query});

  Future<Supplier> supplier(String name);

  /// Gli articoli del fornitore con prezzi e confezioni.
  Future<List<ItemSupplier>> supplierItems(String name);

  /// Ordini ai fornitori, dal più recente.
  Future<List<PurchaseOrderSummary>> purchaseOrders({
    PurchaseOrderFilter filter = PurchaseOrderFilter.open,
    String? supplier,
  });

  Future<PurchaseOrder> purchaseOrder(String name);

  /// Conferma una bozza: la merce risulta in arrivo.
  Future<PurchaseOrder> confirmPurchaseOrder(String name);

  /// Registra la merce arrivata per l'ordine [order]: entra subito in magazzino.
  /// Le righe a zero si saltano (restano da ricevere).
  Future<GoodsReceipt> receive(String order, List<ReceiptLine> lines, {String? deliveryNote});

  /// Cosa ordinare: articoli da comprare sotto il livello di riordino.
  Future<List<PurchaseProposal>> proposals();

  /// Crea gli ordini in bozza (uno per fornitore) per le proposte scelte; [quantities]
  /// cambia la quantità di qualche articolo. Restituisce i numeri degli ordini.
  Future<List<String>> createOrders(List<PurchaseProposal> chosen, {Map<String, double> quantities = const {}});
}

final buyingRepositoryProvider = Provider<BuyingRepository>(
  (ref) => AppConfig.useRealServers
      ? HttpBuyingRepository(ref.watch(apiClientProvider), ({bool forceRenew = false}) async {
          final token = await ref.read(sessionProvider.notifier).validAccessToken(force: forceRenew);
          return (baseUrl: ref.read(sessionProvider)?.tenant.apiBaseUrl, token: token);
        })
      // senza server: ricevere la merce muove le giacenze del magazzino finto
      : FakeBuyingRepository(ref.watch(stockRepositoryProvider) as FakeStockRepository),
);
