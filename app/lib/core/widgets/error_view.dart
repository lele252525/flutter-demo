import 'package:material_ui/material_ui.dart';

import 'package:app_negozi/core/errors/app_exceptions.dart';
import 'package:app_negozi/core/l10n/app_localizations.dart';

/// Messaggio di errore con il pulsante "Riprova".
class ErrorView extends StatelessWidget {
  const ErrorView({super.key, required this.onRetry, this.error});

  final VoidCallback onRetry;

  /// L'errore ricevuto: serve a scegliere il messaggio.
  final Object? error;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.error_outline, size: 48),
          const SizedBox(height: 12),
          Text(
            errorText(l10n, error),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 12),
          FilledButton(onPressed: onRetry, child: Text(l10n.retry)),
        ],
      ),
    );
  }
}

/// Il testo da mostrare per un errore: senza rete, il messaggio del gestionale
/// (422, es. "Mancano 2 Pz di…") oppure il messaggio generico.
String errorText(AppLocalizations l10n, Object? error) => switch (error) {
      NetworkException() => l10n.networkError,
      ValidationException(:final message) => message,
      _ => l10n.genericError,
    };
