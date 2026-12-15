import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Backend finto, in memoria, con i due negozi demo.
///
/// Serve finché non colleghiamo Supabase. I dati hanno la stessa forma
/// (JSON snake_case) che arriverà dal database, così i repository veri
/// cambieranno solo da dove leggono, non come convertono i dati.
class FakeBackend {
  /// Simula il tempo di risposta della rete.
  Future<void> simulateNetwork() => Future.delayed(const Duration(milliseconds: 400));

  final List<Map<String, dynamic>> tenants = [
    {
      'id': 't-ottica-rossi',
      'code': 'OTTICAROSSI',
      'name': 'Ottica Rossi',
      'primary_color': '#1E5AA8',
      'modules': ['catalog', 'promotions'],
    },
    {
      'id': 't-boutique-anna',
      'code': 'BOUTIQUEANNA',
      'name': 'Boutique Anna',
      'primary_color': '#B83280',
      'modules': ['catalog'],
    },
  ];

  final List<Map<String, dynamic>> products = [
    // Ottica Rossi
    {
      'id': 'p1',
      'tenant_id': 't-ottica-rossi',
      'name': {'it': 'Occhiali da sole', 'en': 'Sunglasses'},
      'price': 89,
      'visible': true,
    },
    {
      'id': 'p2',
      'tenant_id': 't-ottica-rossi',
      'name': {'it': 'Lenti a contatto mensili'},
      'price': 25.5,
      'visible': true,
    },
    {
      'id': 'p3',
      'tenant_id': 't-ottica-rossi',
      'name': {'it': 'Montatura in titanio', 'en': 'Titanium frame'},
      'price': 149,
      'visible': false,
    },
    // Boutique Anna
    {
      'id': 'p4',
      'tenant_id': 't-boutique-anna',
      'name': {'it': 'Borsa in pelle', 'en': 'Leather bag'},
      'price': 120,
      'visible': true,
    },
    {
      'id': 'p5',
      'tenant_id': 't-boutique-anna',
      'name': {'it': 'Foulard di seta', 'en': 'Silk scarf'},
      'price': 45,
      'visible': true,
    },
  ];
}

final fakeBackendProvider = Provider<FakeBackend>((ref) => FakeBackend());
