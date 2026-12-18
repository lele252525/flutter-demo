/*
 * Ispirato a ERPNext (erpnext/setup/doctype/company/company.json).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: dati del cedente della fattura elettronica e regime fiscale come nell'MVP "SGA".
 */
package it.appnegozi.shop.erp.selling;

import java.util.LinkedHashMap;
import java.util.Map;

/** I dati dell'azienda che emette DDT e fatture. */
public record Company(String companyName, String taxId, String fiscalCode, String taxRegime, String addressLine,
                      String pincode, String city, String province, String country, String phone, String email,
                      String pec, String iban, String reaOffice, String reaNumber) {

    /** Regimi fiscali della fattura elettronica. */
    public static final Map<String, String> TAX_REGIMES = new LinkedHashMap<>();

    static {
        TAX_REGIMES.put("RF01", "Ordinario");
        TAX_REGIMES.put("RF02", "Contribuenti minimi");
        TAX_REGIMES.put("RF04", "Agricoltura e pesca");
        TAX_REGIMES.put("RF05", "Vendita sali e tabacchi");
        TAX_REGIMES.put("RF06", "Commercio dei fiammiferi");
        TAX_REGIMES.put("RF07", "Editoria");
        TAX_REGIMES.put("RF08", "Telefonia pubblica");
        TAX_REGIMES.put("RF09", "Rivendita documenti di trasporto e sosta");
        TAX_REGIMES.put("RF10", "Intrattenimenti e giochi");
        TAX_REGIMES.put("RF11", "Agenzie di viaggi e turismo");
        TAX_REGIMES.put("RF12", "Agriturismo");
        TAX_REGIMES.put("RF13", "Vendite a domicilio");
        TAX_REGIMES.put("RF14", "Rivendita di beni usati e oggetti d'arte");
        TAX_REGIMES.put("RF15", "Agenzie di vendite all'asta");
        TAX_REGIMES.put("RF16", "IVA per cassa P.A.");
        TAX_REGIMES.put("RF17", "IVA per cassa");
        TAX_REGIMES.put("RF18", "Altro");
        TAX_REGIMES.put("RF19", "Forfettario");
    }

    /** Cosa manca per emettere una fattura elettronica (vuoto = tutto a posto). */
    public java.util.List<String> missingForInvoice() {
        java.util.List<String> missing = new java.util.ArrayList<>();
        if (companyName == null) missing.add("ragione sociale");
        if (taxId == null) missing.add("partita IVA");
        if (addressLine == null) missing.add("indirizzo");
        if (pincode == null) missing.add("CAP");
        if (city == null) missing.add("comune");
        return missing;
    }
}
