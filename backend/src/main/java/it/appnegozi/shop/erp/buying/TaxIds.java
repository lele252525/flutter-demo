package it.appnegozi.shop.erp.buying;

import java.util.Locale;

/**
 * Controlli dei dati fiscali italiani, come nell'MVP "SGA": partita IVA con la cifra di
 * controllo, codice fiscale, IBAN. Il controllo non dice se la partita IVA è attiva: trova
 * solo gli errori di battitura più comuni.
 */
public final class TaxIds {

    private TaxIds() {
    }

    /** Toglie spazi, punti e il prefisso del paese ("IT 012..." diventa "012..."). */
    public static String normalizeVat(String value, String country) {
        if (value == null) {
            return null;
        }
        String v = value.replaceAll("[\\s.\\-]", "").toUpperCase(Locale.ROOT);
        if (country != null && v.startsWith(country) && v.length() > 2) {
            v = v.substring(country.length());
        }
        return v.isEmpty() ? null : v;
    }

    /** Partita IVA italiana: 11 cifre e l'ultima è quella di controllo (algoritmo di Luhn modificato). */
    public static boolean validItalianVat(String vat) {
        if (vat == null || !vat.matches("\\d{11}")) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            int d = vat.charAt(i) - '0';
            if (i % 2 == 1) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
        }
        int check = (10 - sum % 10) % 10;
        return check == vat.charAt(10) - '0';
    }

    /** Codice fiscale: 16 caratteri (persone) oppure 11 cifre (società). */
    public static String normalizeFiscalCode(String value) {
        if (value == null) {
            return null;
        }
        String v = value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        return v.isEmpty() ? null : v;
    }

    public static boolean validFiscalCode(String code) {
        return code != null && (code.matches("[A-Z0-9]{16}") || code.matches("\\d{11}"));
    }

    /** IBAN senza spazi, in maiuscolo; controllo del formato e delle due cifre di controllo (mod 97). */
    public static String normalizeIban(String value) {
        if (value == null) {
            return null;
        }
        String v = value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        return v.isEmpty() ? null : v;
    }

    public static boolean validIban(String iban) {
        if (iban == null || !iban.matches("[A-Z]{2}\\d{2}[A-Z0-9]{11,30}")) {
            return false;
        }
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        int mod = 0;
        for (char c : rearranged.toCharArray()) {
            String digits = Character.isDigit(c) ? String.valueOf(c) : String.valueOf(c - 'A' + 10);
            for (char d : digits.toCharArray()) {
                mod = (mod * 10 + (d - '0')) % 97;
            }
        }
        return mod == 1;
    }
}
