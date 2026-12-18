import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/selling.dart';
import 'package:app_negozi/data/repositories/fake/fake_selling_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/http/http_selling_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Contratto per le vendite del gestionale: clienti, ordini dei clienti e DDT
/// (≈ un'interfaccia DAO in Java). Offerte, fatture e incassi si fanno dal gestionale web.
abstract interface class SellingRepository {
  /// Clienti attivi; [query] cerca in nome, codice, partita IVA, codice fiscale e città.
  Future<List<CustomerSummary>> customers({String? query});

  Future<Customer> customer(String name);

  /// Ordini dei clienti, prima le bozze e poi dal più recente.
  Future<List<SalesOrderSummary>> salesOrders({
    SalesOrderFilter filter = SalesOrderFilter.toDeliver,
    String? customer,
  });

  Future<SalesOrder> salesOrder(String name);

  /// Conferma una bozza: la merce resta impegnata per il cliente.
  Future<SalesOrder> confirmSalesOrder(String name);

  /// Spedisce la merce dell'ordine [order]: crea il DDT con le righe e il trasporto e lo
  /// emette (prende il numero, la merce esce dal magazzino). Le righe a zero si saltano.
  Future<DeliveryNote> ship(String order, List<ShipLine> lines, {Shipment shipment = const Shipment()});

  /// DDT e resi, prima le bozze e poi dal più recente.
  Future<List<DeliveryNoteSummary>> deliveryNotes({
    DeliveryNoteFilter filter = DeliveryNoteFilter.all,
    String? customer,
  });

  Future<DeliveryNote> deliveryNote(String name);
}

final sellingRepositoryProvider = Provider<SellingRepository>(
  (ref) => AppConfig.useRealServers
      ? HttpSellingRepository(ref.watch(apiClientProvider), ({bool forceRenew = false}) async {
          final token = await ref.read(sessionProvider.notifier).validAccessToken(force: forceRenew);
          return (baseUrl: ref.read(sessionProvider)?.tenant.apiBaseUrl, token: token);
        })
      // senza server: spedire la merce muove le giacenze del magazzino finto
      : FakeSellingRepository(ref.watch(stockRepositoryProvider) as FakeStockRepository),
);
