import 'package:freezed_annotation/freezed_annotation.dart';

part 'tenant.freezed.dart';
part 'tenant.g.dart';

/// Nomi dei moduli attivabili per negozio.
abstract final class TenantModules {
  static const catalog = 'catalog';
  static const promotions = 'promotions';
}

/// Un negozio (tenant) con la sua configurazione.
/// freezed genera copyWith, ==, hashCode, toString, fromJson e toJson
/// (≈ un record Java con Lombok e Jackson).
@freezed
abstract class Tenant with _$Tenant {
  // Costruttore privato vuoto: serve per poter aggiungere metodi propri (hasModule).
  const Tenant._();

  const factory Tenant({
    required String id,
    required String code,
    required String name,
    required String primaryColor, // es. '#1E5AA8'
    @Default(<String>[]) List<String> modules,
    // Il backend Spring Boot che serve questo negozio (null nei dati finti).
    String? apiBaseUrl,
  }) = _Tenant;

  factory Tenant.fromJson(Map<String, dynamic> json) => _$TenantFromJson(json);

  bool hasModule(String module) => modules.contains(module);
}
