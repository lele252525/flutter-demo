import 'package:material_ui/material_ui.dart';

/// Testi in più lingue salvati come {'it': ..., 'en': ...}.
extension LocalizedText on Map<String, String> {
  /// Il testo nella lingua del telefono; se manca, l'italiano.
  String inLocale(Locale locale) =>
      this[locale.languageCode] ?? this['it'] ?? (isEmpty ? '' : values.first);
}
