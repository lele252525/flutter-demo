import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:app_negozi/app/session.dart';
import 'package:app_negozi/core/config/app_config.dart';
import 'package:app_negozi/data/models/manufacturing.dart';
import 'package:app_negozi/data/repositories/fake/fake_manufacturing_repository.dart';
import 'package:app_negozi/data/repositories/fake/fake_stock_repository.dart';
import 'package:app_negozi/data/repositories/http/http_manufacturing_repository.dart';
import 'package:app_negozi/data/repositories/stock_repository.dart';
import 'package:app_negozi/data/services/api_client.dart';

/// Contratto per la produzione del gestionale: distinte base e ordini di produzione
/// (≈ un'interfaccia DAO in Java).
abstract interface class ManufacturingRepository {
  /// Distinte; [query] cerca in codice e nome del prodotto, [releasedOnly] solo quelle da cui si produce.
  Future<List<BomSummary>> boms({String? query, bool releasedOnly = false});

  /// Le distinte di un articolo (tutte le versioni).
  Future<List<BomSummary>> bomsOf(String itemCode);

  /// Scheda di una distinta con il costo standard al pezzo.
  Future<BomDetail> bom(String name);

  /// Costi per la quantità indicata (null = lotto standard).
  Future<BomCosts> costs(String name, {double? quantity});

  /// Componenti da prelevare per [quantity] pezzi e quanto ce n'è.
  Future<Requirements> requirements(String name, double quantity, {String? warehouse});

  /// Nuovo ordine di produzione dalla distinta. Con [confirm] si registra subito la produzione
  /// (componenti fuori, prodotto dentro); altrimenti resta in bozza e impegna i componenti.
  Future<WorkOrder> produce(String bom, double quantity, {String? warehouse, bool confirm = true});

  /// Ordini di produzione, dal più recente.
  Future<List<WorkOrderSummary>> workOrders({WorkOrderStatus? status});

  Future<WorkOrder> workOrder(String name);

  /// Conferma una bozza: il magazzino cambia.
  Future<WorkOrder> confirmWorkOrder(String name);
}

final manufacturingRepositoryProvider = Provider<ManufacturingRepository>(
  (ref) => AppConfig.useRealServers
      ? HttpManufacturingRepository(ref.watch(apiClientProvider), ({bool forceRenew = false}) async {
          final token = await ref.read(sessionProvider.notifier).validAccessToken(force: forceRenew);
          return (baseUrl: ref.read(sessionProvider)?.tenant.apiBaseUrl, token: token);
        })
      // senza server: la produzione muove le giacenze del magazzino finto
      : FakeManufacturingRepository(ref.watch(stockRepositoryProvider) as FakeStockRepository),
);
