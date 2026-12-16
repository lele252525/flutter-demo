import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

/// 89 → "89,00 €" (italiano) oppure "€89.00" (inglese).
String formatPrice(double price, Locale locale) =>
    NumberFormat.currency(locale: locale.toString(), symbol: '€').format(price);

/// 1250 → "1.250", 0.5 → "0,5" (fino a 3 decimali, come le quantità del gestionale).
String formatQuantity(double quantity, Locale locale) =>
    NumberFormat('#,##0.###', locale.toString()).format(quantity);

/// Data e ora brevi: "15/12/2026 17:17".
String formatDateTime(DateTime date, Locale locale) =>
    DateFormat.yMd(locale.toString()).add_Hm().format(date);

/// Solo la data: "15/12/2026".
String formatDate(DateTime date, Locale locale) => DateFormat.yMd(locale.toString()).format(date);
