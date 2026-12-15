// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'product.dart';

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

_Product _$ProductFromJson(Map<String, dynamic> json) => _Product(
  id: json['id'] as String,
  tenantId: json['tenant_id'] as String,
  categoryId: json['category_id'] as String?,
  name: Map<String, String>.from(json['name'] as Map),
  description:
      (json['description'] as Map<String, dynamic>?)?.map(
        (k, e) => MapEntry(k, e as String),
      ) ??
      const <String, String>{},
  price: (json['price'] as num).toDouble(),
  visible: json['visible'] as bool? ?? true,
  imageUrl: json['image_url'] as String?,
);

Map<String, dynamic> _$ProductToJson(_Product instance) => <String, dynamic>{
  'id': instance.id,
  'tenant_id': instance.tenantId,
  'category_id': instance.categoryId,
  'name': instance.name,
  'description': instance.description,
  'price': instance.price,
  'visible': instance.visible,
  'image_url': instance.imageUrl,
};
