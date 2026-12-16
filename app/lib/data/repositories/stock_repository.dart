import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/stock.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/http/http_stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Contratto per il magazzino del gestionale (≈ un'interfaccia DAO in Java).
abstract interface class StockRepository {
  /// Articoli attivi con la giacenza; [query] cerca in nome, codice e codice a barre.
  Future<List<StockItem>> searchItems({String? query, StockFilter filter = StockFilter.all});

  /// Lotti con merce che scadono entro i giorni di preavviso del gestionale (scaduti compresi).
  Future<List<BatchStock>> expiringBatches();

  /// Scheda di un articolo.
  Future<ItemDetail> item(String code);

  /// Articolo dal codice a barre letto con la fotocamera; null se non esiste.
  Future<ItemDetail?> itemByBarcode(String barcode);

  /// Ultimi movimenti di un articolo, dal più recente.
  Future<List<StockMovement>> movements(String itemCode, {int limit = 20});

  /// Magazzini in cui si può caricare merce.
  Future<List<Warehouse>> warehouses();

  /// Registra e conferma un carico: la giacenza cambia subito.
  Future<ReceiptResult> receive({required Warehouse warehouse, required List<ReceiptLine> lines, String? notes});
}

final stockRepositoryProvider = Provider<StockRepository>(
  (ref) => AppConfig.useRealServers
      ? HttpStockRepository(ref.watch(apiClientProvider), ({bool forceRenew = false}) async {
          final token = await ref.read(sessionProvider.notifier).validAccessToken(force: forceRenew);
          return (baseUrl: ref.read(sessionProvider)?.tenant.apiBaseUrl, token: token);
        })
      : FakeStockRepository(),
);
