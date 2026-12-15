// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'tenant.dart';

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

_Tenant _$TenantFromJson(Map<String, dynamic> json) => _Tenant(
  id: json['id'] as String,
  code: json['code'] as String,
  name: json['name'] as String,
  primaryColor: json['primary_color'] as String,
  modules:
      (json['modules'] as List<dynamic>?)?.map((e) => e as String).toList() ??
      const <String>[],
  apiBaseUrl: json['api_base_url'] as String?,
);

Map<String, dynamic> _$TenantToJson(_Tenant instance) => <String, dynamic>{
  'id': instance.id,
  'code': instance.code,
  'name': instance.name,
  'primary_color': instance.primaryColor,
  'modules': instance.modules,
  'api_base_url': instance.apiBaseUrl,
};
