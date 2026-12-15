/*
 * Tradotto da Frappe Framework (frappe/model/naming.py: make_autoname, getseries),
 * usato da ERPNext. Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java;
 * contatore aggiornato con un'unica istruzione SQL atomica.
 */
package it.appnegozi.shop.erp.core;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Numerazione automatica dei documenti, come le "naming series" di ERPNext.
 *
 * <p>Il modello è diviso da punti: {@code "MAT-STE-.YYYY.-"} diventa
 * {@code MAT-STE-2026-00001}, {@code MAT-STE-2026-00002}, ... Le parti speciali:
 * {@code YYYY} anno, {@code YY} anno a due cifre, {@code MM} mese, {@code DD}
 * giorno, {@code ###} numero progressivo con tante cifre quanti i #. Se il
 * modello non ha #, il numero ha 5 cifre ({@code #####}), come in Frappe.
 *
 * <p>Il contatore è per prefisso (tabella {@code series}): con l'anno nel
 * prefisso la numerazione riparte ogni anno.
 */
@Component
public class NamingSeries {

    private final JdbcClient jdbc;

    public NamingSeries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Il prossimo nome libero per il modello indicato, alla data indicata. */
    public String next(String pattern, LocalDate date) {
        String effective = pattern.contains("#") ? pattern : pattern + ".#####";
        StringBuilder prefix = new StringBuilder();
        int digits = 0;
        for (String part : effective.split("\\.")) {
            if (!part.isEmpty() && part.chars().allMatch(c -> c == '#')) {
                digits = part.length();
                break; // in Frappe il progressivo chiude il nome
            }
            prefix.append(switch (part) {
                case "YYYY" -> String.valueOf(date.getYear());
                case "YY" -> String.format("%02d", date.getYear() % 100);
                case "MM" -> String.format("%02d", date.getMonthValue());
                case "DD" -> String.format("%02d", date.getDayOfMonth());
                default -> part;
            });
        }
        long current = jdbc.sql("""
                        insert into series (name, current) values (:prefix, 1)
                        on conflict (name) do update set current = series.current + 1
                        returning current""")
                .param("prefix", prefix.toString())
                .query(Long.class)
                .single();
        return prefix + String.format("%0" + digits + "d", current);
    }
}
