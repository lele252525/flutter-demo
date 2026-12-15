import 'dart:async';
import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:http/http.dart' as http;

import 'package:app_negozi/core/errors/app_exceptions.dart';

/// Risposta del server già decodificata dal JSON.
class ApiResponse {
  const ApiResponse(this.statusCode, this.body);

  final int statusCode;

  /// Il JSON decodificato: una Map, una List, oppure null se il corpo è vuoto.
  final Object? body;

  bool get isOk => statusCode >= 200 && statusCode < 300;

  /// Il codice d'errore dei nostri server, es. {"code":"TENANT_NOT_FOUND"}.
  String? get errorCode => switch (body) {
        {'code': final String code} => code,
        _ => null,
      };

  Map<String, dynamic> get json => body as Map<String, dynamic>;

  List<dynamic> get jsonList => body as List<dynamic>;
}

/// Piccolo client HTTP per JSON (≈ un RestClient di Spring).
///
/// - aggiunge le intestazioni e, se c'è, il token (`Authorization: Bearer ...`);
/// - trasforma la mancanza di rete in [NetworkException];
/// - non decide cosa significa un errore: lo fanno i repository.
class ApiClient {
  ApiClient(this._http, {this.timeout = const Duration(seconds: 15)});

  final http.Client _http;
  final Duration timeout;

  Future<ApiResponse> get(Uri url, {String? token}) =>
      _send(() => _http.get(url, headers: _headers(token)));

  Future<ApiResponse> post(Uri url, Object body, {String? token}) =>
      _send(() => _http.post(url, headers: _headers(token), body: jsonEncode(body)));

  Map<String, String> _headers(String? token) => {
        'Accept': 'application/json',
        'Content-Type': 'application/json; charset=utf-8',
        if (token != null) 'Authorization': 'Bearer $token',
      };

  Future<ApiResponse> _send(Future<http.Response> Function() request) async {
    final http.Response response;
    try {
      response = await request().timeout(timeout);
    } on http.ClientException {
      throw const NetworkException();
    } on TimeoutException {
      throw const NetworkException();
    }
    // utf8.decode: i testi con accenti arrivano giusti anche se il server
    // non indica il charset.
    final text = utf8.decode(response.bodyBytes);
    Object? body;
    if (text.isNotEmpty) {
      try {
        body = jsonDecode(text);
      } on FormatException {
        body = null; // es. una pagina HTML di errore di un proxy
      }
    }
    return ApiResponse(response.statusCode, body);
  }
}

/// Un solo client per tutta l'app (riusa le connessioni).
final apiClientProvider = Provider<ApiClient>((ref) {
  final client = http.Client();
  ref.onDispose(client.close);
  return ApiClient(client);
});
