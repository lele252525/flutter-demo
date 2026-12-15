/*
 * Controllo dei codici a barre come in ERPNext (erpnext/stock/doctype/item/item.py:
 * validate_barcode, che usa la libreria python-barcodenumber).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: la libreria Python è sostituita da un controllo Java della cifra di
 * controllo GS1 (EAN/UPC/GTIN/JAN) e ISBN; gli altri tipi non vengono controllati.
 */
package it.appnegozi.shop.erp.stock.item;

import java.util.Set;

/** I tipi ammessi (opzioni del campo barcode_type) e il controllo della cifra finale. */
public final class BarcodeCheck {

    /** Le opzioni di ERPNext (item_barcode.json). */
    public static final Set<String> TYPES = Set.of("EAN", "UPC-A", "CODE-39", "EAN-13", "EAN-8", "GS1", "GTIN",
            "GTIN-14", "ISBN", "ISBN-10", "ISBN-13", "ISSN", "JAN", "PZN", "UPC");

    private BarcodeCheck() {
    }

    /** true se il codice è valido per il tipo, o se il tipo non ha un controllo. */
    public static boolean isValid(String type, String code) {
        String t = type.replace("-", "").toUpperCase();
        return switch (t) {
            case "EAN" -> digits(code, 8, 13) && gs1(code);
            case "EAN13", "JAN" -> digits(code, 13) && gs1(code);
            case "EAN8" -> digits(code, 8) && gs1(code);
            case "UPCA", "UPC" -> digits(code, 12) && gs1(code);
            case "GTIN" -> digits(code, 8, 12, 13, 14) && gs1(code);
            case "GTIN14" -> digits(code, 14) && gs1(code);
            case "ISBN" -> isbn10(code) || (digits(code, 13) && gs1(code));
            case "ISBN10" -> isbn10(code);
            case "ISBN13" -> digits(code, 13) && gs1(code);
            default -> true;
        };
    }

    private static boolean digits(String code, int... lengths) {
        if (!code.chars().allMatch(Character::isDigit)) {
            return false;
        }
        for (int length : lengths) {
            if (code.length() == length) {
                return true;
            }
        }
        return false;
    }

    /** Cifra di controllo GS1: da destra, pesi 3 e 1 alternati. */
    private static boolean gs1(String code) {
        int sum = 0;
        for (int i = code.length() - 2, weight = 3; i >= 0; i--, weight = 4 - weight) {
            sum += (code.charAt(i) - '0') * weight;
        }
        return (10 - sum % 10) % 10 == code.charAt(code.length() - 1) - '0';
    }

    private static boolean isbn10(String code) {
        if (code.length() != 10) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            char c = code.charAt(i);
            int value;
            if (i == 9 && (c == 'X' || c == 'x')) {
                value = 10;
            } else if (Character.isDigit(c)) {
                value = c - '0';
            } else {
                return false;
            }
            sum += value * (10 - i);
        }
        return sum % 11 == 0;
    }
}
