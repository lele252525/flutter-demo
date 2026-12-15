import 'package:app_negozi/data/models/product.dart';
import 'package:app_negozi/data/repositories/product_repository.dart';
import 'package:app_negozi/data/services/fake_backend.dart';

class FakeProductRepository implements ProductRepository {
  FakeProductRepository(this._backend);

  final FakeBackend _backend;

  @override
  Future<List<Product>> getVisibleProducts(String tenantId) async {
    final all = await getAllProducts(tenantId);
    return all.where((p) => p.visible).toList();
  }

  @override
  Future<List<Product>> getAllProducts(String tenantId) async {
    await _backend.simulateNetwork();
    return _backend.products
        .where((json) => json['tenant_id'] == tenantId)
        .map(Product.fromJson)
        .toList();
  }
}
