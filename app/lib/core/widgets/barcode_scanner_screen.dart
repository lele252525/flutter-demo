import 'package:material_ui/material_ui.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import 'package:app_negozi/core/l10n/app_localizations.dart';

/// Esito di un codice letto in modalità continua: il messaggio da mostrare
/// sotto l'inquadratura ("Aggiunto: …" oppure "Nessun articolo con …").
typedef ScanFeedback = ({String message, bool ok});

/// Lettura dei codici a barre con la fotocamera.
///
/// - Senza [onCode]: legge **un** codice e torna indietro con il valore
///   (`Navigator.pop(codice)`), come una finestra di scelta.
/// - Con [onCode]: resta aperta e legge un codice dopo l'altro (carico merce);
///   per ogni codice chiama [onCode] e mostra il messaggio che restituisce.
///
/// Si può sempre anche scrivere il codice a mano.
class BarcodeScannerScreen extends StatefulWidget {
  const BarcodeScannerScreen({super.key, this.onCode});

  final Future<ScanFeedback> Function(String code)? onCode;

  @override
  State<BarcodeScannerScreen> createState() => _BarcodeScannerScreenState();
}

class _BarcodeScannerScreenState extends State<BarcodeScannerScreen> {
  final _controller = MobileScannerController(formats: const [
    BarcodeFormat.ean13,
    BarcodeFormat.ean8,
    BarcodeFormat.upcA,
    BarcodeFormat.upcE,
    BarcodeFormat.code128,
    BarcodeFormat.code39,
    BarcodeFormat.qrCode,
  ]);
  final _typed = TextEditingController();

  ScanFeedback? _feedback;
  bool _busy = false;

  /// L'ultimo codice letto e quando: la fotocamera vede lo stesso codice
  /// molte volte al secondo, e va contato una volta sola.
  String? _lastCode;
  DateTime _lastAt = DateTime(0);

  @override
  void dispose() {
    _controller.dispose();
    _typed.dispose();
    super.dispose();
  }

  Future<void> _handle(String raw) async {
    final code = raw.trim();
    if (code.isEmpty || _busy) return;
    final now = DateTime.now();
    if (code == _lastCode && now.difference(_lastAt) < const Duration(milliseconds: 1500)) return;
    _lastCode = code;
    _lastAt = now;

    final onCode = widget.onCode;
    if (onCode == null) {
      Navigator.of(context).pop(code);
      return;
    }
    setState(() => _busy = true);
    try {
      final feedback = await onCode(code);
      if (mounted) setState(() => _feedback = feedback);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final feedback = _feedback;

    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.scannerTitle),
        actions: [
          IconButton(
            tooltip: l10n.torch,
            icon: const Icon(Icons.flashlight_on_outlined),
            onPressed: _controller.toggleTorch,
          ),
          if (widget.onCode != null)
            TextButton(onPressed: () => Navigator.of(context).pop(), child: Text(l10n.done)),
        ],
      ),
      body: Column(
        children: [
          Expanded(
            child: Stack(
              fit: StackFit.expand,
              children: [
                MobileScanner(
                  controller: _controller,
                  onDetect: (capture) {
                    final value = capture.barcodes.firstOrNull?.rawValue;
                    if (value != null) _handle(value);
                  },
                  errorBuilder: (context, error) => Center(
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Text(l10n.cameraUnavailable, textAlign: TextAlign.center),
                    ),
                  ),
                ),
                // Riquadro di mira al centro
                IgnorePointer(
                  child: Center(
                    child: Container(
                      width: 260,
                      height: 150,
                      decoration: BoxDecoration(
                        border: Border.all(color: Colors.white, width: 3),
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                  ),
                ),
                Positioned(
                  left: 0,
                  right: 0,
                  bottom: 16,
                  child: Text(
                    l10n.scannerHint,
                    textAlign: TextAlign.center,
                    style: const TextStyle(color: Colors.white, shadows: [Shadow(blurRadius: 6)]),
                  ),
                ),
                if (_busy) const Center(child: CircularProgressIndicator()),
              ],
            ),
          ),
          if (feedback != null)
            Material(
              color: feedback.ok ? scheme.primaryContainer : scheme.errorContainer,
              child: ListTile(
                leading: Icon(feedback.ok ? Icons.check_circle_outline : Icons.error_outline),
                title: Text(feedback.message),
              ),
            ),
          SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
              child: Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _typed,
                      keyboardType: TextInputType.number,
                      decoration: InputDecoration(labelText: l10n.typeCode, border: const OutlineInputBorder()),
                      onSubmitted: (value) {
                        _lastCode = null; // scritto a mano: vale sempre
                        _handle(value);
                        _typed.clear();
                      },
                    ),
                  ),
                  const SizedBox(width: 12),
                  FilledButton(
                    onPressed: () {
                      _lastCode = null;
                      _handle(_typed.text);
                      _typed.clear();
                    },
                    child: Text(l10n.use),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
