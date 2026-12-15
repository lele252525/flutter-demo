import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Dove l'app ricorda l'accesso tra un'apertura e l'altra.
abstract interface class SessionStore {
  Future<Map<String, dynamic>?> read();

  Future<void> write(Map<String, dynamic> data);

  Future<void> clear();
}

/// Salvataggio cifrato: Keystore su Android, Keychain su iOS.
/// Se il salvataggio non è disponibile l'app funziona lo stesso, solo che
/// alla prossima apertura bisognerà rientrare.
class SecureSessionStore implements SessionStore {
  SecureSessionStore([FlutterSecureStorage? storage]) : _storage = storage ?? const FlutterSecureStorage();

  static const _key = 'sessione';
  final FlutterSecureStorage _storage;

  @override
  Future<Map<String, dynamic>?> read() async {
    try {
      final value = await _storage.read(key: _key);
      return value == null ? null : jsonDecode(value) as Map<String, dynamic>;
    } catch (error) {
      debugPrint('Accesso salvato non leggibile: $error');
      return null;
    }
  }

  @override
  Future<void> write(Map<String, dynamic> data) async {
    try {
      await _storage.write(key: _key, value: jsonEncode(data));
    } catch (error) {
      debugPrint('Accesso non salvato: $error');
    }
  }

  @override
  Future<void> clear() async {
    try {
      await _storage.delete(key: _key);
    } catch (error) {
      debugPrint('Accesso non cancellato: $error');
    }
  }
}

/// In memoria: per i test.
class MemorySessionStore implements SessionStore {
  MemorySessionStore([this.data]);

  Map<String, dynamic>? data;

  @override
  Future<Map<String, dynamic>?> read() async => data;

  @override
  Future<void> write(Map<String, dynamic> data) async => this.data = data;

  @override
  Future<void> clear() async => data = null;
}

final sessionStoreProvider = Provider<SessionStore>((ref) => SecureSessionStore());

/// L'ora attuale: nei test si può spostare avanti di 30 giorni.
final clockProvider = Provider<DateTime Function()>((ref) => DateTime.now);
