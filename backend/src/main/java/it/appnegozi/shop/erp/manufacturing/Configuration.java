package it.appnegozi.shop.erp.manufacturing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Le scelte su una distinta configurabile: vista, alternative scelte, accessori esclusi,
 * valori dei parametri. {@code complete}: tutte le righe, solo per guardare la struttura.
 */
public record Configuration(String view, Set<UUID> chosen, Set<UUID> excluded, Map<String, Double> parameters,
                            boolean complete) {

    public Configuration {
        view = view == null || view.isBlank() ? Bom.VIEW_PRODUCTION : view;
        chosen = chosen == null ? Set.of() : Set.copyOf(chosen);
        excluded = excluded == null ? Set.of() : Set.copyOf(excluded);
        Map<String, Double> p = new LinkedHashMap<>();
        if (parameters != null) parameters.forEach((k, v) -> p.put(k.strip().toUpperCase(), v));
        parameters = Map.copyOf(p);
    }

    /** Configurazione predefinita per la produzione. */
    public static Configuration production() {
        return new Configuration(Bom.VIEW_PRODUCTION, null, null, null, false);
    }

    public static Configuration of(String view) {
        return new Configuration(view, null, null, null, false);
    }

    public static Configuration all(String view) {
        return new Configuration(view, null, null, null, true);
    }

    public boolean isDefault() {
        return chosen.isEmpty() && excluded.isEmpty() && parameters.isEmpty();
    }

    /** Forma compatta salvata sull'ordine: {@code v=Production;s=id,id;e=id;p=L:1.25}. */
    public String encode() {
        List<String> parts = new ArrayList<>();
        parts.add("v=" + view);
        if (!chosen.isEmpty()) parts.add("s=" + String.join(",", chosen.stream().map(UUID::toString).sorted().toList()));
        if (!excluded.isEmpty()) parts.add("e=" + String.join(",", excluded.stream().map(UUID::toString).sorted().toList()));
        if (!parameters.isEmpty()) {
            parts.add("p=" + String.join(",", parameters.entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .map(e -> e.getKey() + ":" + BigDecimal.valueOf(e.getValue()).stripTrailingZeros().toPlainString())
                    .toList()));
        }
        return String.join(";", parts);
    }

    /** Il contrario di {@link #encode()}; {@code null} o vuoto = predefinita di produzione. */
    public static Configuration decode(String text) {
        if (text == null || text.isBlank()) {
            return production();
        }
        String view = Bom.VIEW_PRODUCTION;
        Set<UUID> chosen = new LinkedHashSet<>();
        Set<UUID> excluded = new LinkedHashSet<>();
        Map<String, Double> params = new LinkedHashMap<>();
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String key = part.substring(0, eq).strip();
            String value = part.substring(eq + 1).strip();
            switch (key) {
                case "v" -> view = value;
                case "s" -> chosen.addAll(ids(value));
                case "e" -> excluded.addAll(ids(value));
                case "p" -> params.putAll(parameters(value));
                default -> { }
            }
        }
        return new Configuration(view, chosen, excluded, params, false);
    }

    /** Elenco di identificativi separati da virgola. */
    public static List<UUID> ids(String text) {
        List<UUID> out = new ArrayList<>();
        if (text == null) return out;
        for (String s : text.split(",")) {
            if (!s.isBlank()) {
                try {
                    out.add(UUID.fromString(s.strip()));
                } catch (IllegalArgumentException e) {
                    throw new it.appnegozi.shop.erp.core.ValidationError("Scelta non valida: " + s.strip());
                }
            }
        }
        return out;
    }

    /** {@code L:1.25,H:2} (anche con la virgola decimale nel valore se separato da punto e virgola). */
    public static Map<String, Double> parameters(String text) {
        Map<String, Double> out = new LinkedHashMap<>();
        if (text == null) return out;
        for (String s : text.split(",")) {
            int colon = s.indexOf(':');
            if (colon <= 0) continue;
            try {
                out.put(s.substring(0, colon).strip().toUpperCase(), Double.parseDouble(s.substring(colon + 1).strip()));
            } catch (NumberFormatException e) {
                throw new it.appnegozi.shop.erp.core.ValidationError("Valore non valido per " + s.substring(0, colon).strip());
            }
        }
        return out;
    }
}
