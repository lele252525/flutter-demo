import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

/// 89 → "89,00 €" (italiano) oppure "€89.00" (inglese).
String formatPrice(double price, Locale locale) =>
    NumberFormat.currency(locale: locale.toString(), symbol: '€').format(price);
