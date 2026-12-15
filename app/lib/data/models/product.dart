import 'package:freezed_annotation/freezed_annotation.dart';

part 'product.freezed.dart';
part 'product.g.dart';

/// Un prodotto del catalogo. I testi sono in più lingue: {'it': ..., 'en': ...}.
@freezed
abstract class Product with _$Product {
  const factory Product({
    required String id,
    required String tenantId,
    String? categoryId,
    required Map<String, String> name,
    @Default(<String, String>{}) Map<String, String> description,
    required double price,
    @Default(true) bool visible,
    String? imageUrl,
  }) = _Product;

  factory Product.fromJson(Map<String, dynamic> json) => _$ProductFromJson(json);
}
