package it.appnegozi.shop.erp.manufacturing;

import it.appnegozi.shop.erp.core.ValidationError;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Risolve una configurazione su una distinta: quali righe valgono e con che valore di
 * parametro. Uno solo per tutto un calcolo a più livelli: i parametri valgono per codice a
 * ogni livello e le righe scelte si riconoscono dal loro identificativo.
 */
final class BomResolver {

    /** Riga attiva con il valore del suo parametro (1 se non ne ha). */
    record Active(Bom.Row row, double parameterValue) {
        double effectiveQty() {
            return row.effectiveQty(parameterValue);
        }
    }

    private static final int MAX_ROUNDS = 50;

    private final Configuration config;
    private final Set<UUID> seenConditioned = new HashSet<>();
    private final Set<String> description = new LinkedHashSet<>();
    private final Map<String, List<Active>> cache = new HashMap<>();

    BomResolver(Configuration config) {
        this.config = config;
    }

    Configuration config() {
        return config;
    }

    /** Righe compatibili con la vista della configurazione. */
    static boolean inView(Bom.Row row, String view) {
        return Bom.VIEW_ALL.equals(view) || Bom.viewsOverlap(row.bomView(), view);
    }

    List<Active> active(Bom bom) {
        return cache.computeIfAbsent(bom.name(), n -> resolve(bom));
    }

    private List<Active> resolve(Bom bom) {
        List<Bom.Row> candidates = bom.items().stream().filter(r -> inView(r, config.view())).toList();
        candidates.stream().filter(Bom.Row::conditioned).forEach(r -> seenConditioned.add(r.name()));

        if (config.complete()) {
            return candidates.stream().map(r -> new Active(r, r.parameter() == null ? 1 : defaultOrOne(bom, r.parameter())))
                    .toList();
        }

        // ---- alternative: una per gruppo ----
        Map<String, List<Bom.Row>> groups = new LinkedHashMap<>();
        for (Bom.Row r : candidates) {
            if (r.variantGroup() != null) groups.computeIfAbsent(r.variantGroup(), g -> new ArrayList<>()).add(r);
        }
        Map<String, Bom.Row> selected = new LinkedHashMap<>();
        Set<String> explicitGroups = new HashSet<>();
        for (var e : groups.entrySet()) {
            List<Bom.Row> explicit = e.getValue().stream().filter(r -> config.chosen().contains(r.name())).toList();
            if (explicit.size() > 1) {
                throw new ValidationError("Per " + e.getKey() + " si sceglie una sola alternativa");
            }
            if (explicit.size() == 1) {
                selected.put(e.getKey(), explicit.getFirst());
                explicitGroups.add(e.getKey());
            } else {
                selected.put(e.getKey(), e.getValue().stream().filter(Bom.Row::isDefault).findFirst()
                        .orElse(e.getValue().getFirst()));
            }
        }

        // ---- accessori ----
        Set<UUID> optionalIn = new LinkedHashSet<>();
        for (Bom.Row r : candidates) {
            if (r.isOptional() && (config.chosen().contains(r.name())
                    || (r.isDefault() && !config.excluded().contains(r.name())))) {
                optionalIn.add(r.name());
            }
        }

        // ---- vincoli "richiede": si aggiunge quello che serve ----
        for (int round = 0; round < MAX_ROUNDS; round++) {
            boolean changed = false;
            Set<String> included = includedItems(candidates, selected, optionalIn);
            for (Bom.Constraint c : bom.constraints()) {
                if (!Bom.REQUIRES.equals(c.constraintType())) continue;
                if (!included.contains(c.ifItem()) || included.contains(c.thenItem())) continue;
                Optional<Bom.Row> target = candidates.stream().filter(r -> r.itemCode().equals(c.thenItem())).findFirst();
                if (target.isEmpty()) {
                    throw new ValidationError(c.ifItem() + " richiede " + c.thenItem() + ", che non è in questa vista");
                }
                Bom.Row t = target.get();
                if (t.isOptional()) {
                    if (config.excluded().contains(t.name())) {
                        throw new ValidationError(c.ifItem() + " richiede " + c.thenItem() + ", che è stato escluso");
                    }
                    optionalIn.add(t.name());
                } else if (t.variantGroup() != null) {
                    String g = t.variantGroup();
                    if (explicitGroups.contains(g) && !selected.get(g).name().equals(t.name())) {
                        throw new ValidationError(c.ifItem() + " richiede " + c.thenItem() + ", ma per " + g
                                + " è stato scelto " + selected.get(g).itemCode());
                    }
                    selected.put(g, t);
                    explicitGroups.add(g);
                }
                changed = true;
            }
            if (!changed) break;
        }

        // ---- vincoli "esclude" ----
        Set<String> included = includedItems(candidates, selected, optionalIn);
        for (Bom.Constraint c : bom.constraints()) {
            if (Bom.EXCLUDES.equals(c.constraintType()) && included.contains(c.ifItem())
                    && included.contains(c.thenItem())) {
                throw new ValidationError("Combinazione non ammessa: " + c.ifItem() + " esclude " + c.thenItem()
                        + (c.remarks() == null ? "" : " (" + c.remarks() + ")"));
            }
        }

        // ---- righe attive e parametri ----
        List<Active> out = new ArrayList<>();
        for (Bom.Row r : candidates) {
            boolean in = (r.variantGroup() == null && !r.isOptional())
                    || (r.variantGroup() != null && selected.get(r.variantGroup()).name().equals(r.name()))
                    || (r.isOptional() && optionalIn.contains(r.name()));
            if (!in) continue;
            double value = r.parameter() == null ? 1 : parameterValue(bom, r.parameter());
            out.add(new Active(r, value));
        }
        selected.forEach((g, r) -> description.add(g + ": " + r.itemCode()));
        candidates.stream().filter(r -> r.isOptional() && optionalIn.contains(r.name()))
                .forEach(r -> description.add("con " + r.itemCode()));
        return out;
    }

    private static Set<String> includedItems(List<Bom.Row> candidates, Map<String, Bom.Row> selected, Set<UUID> optionalIn) {
        Set<String> items = new HashSet<>();
        for (Bom.Row r : candidates) {
            if (r.variantGroup() == null && !r.isOptional()) items.add(r.itemCode());
            else if (r.isOptional() && optionalIn.contains(r.name())) items.add(r.itemCode());
        }
        selected.values().forEach(r -> items.add(r.itemCode()));
        return items;
    }

    private static double defaultOrOne(Bom bom, String code) {
        return bom.parameters().stream().filter(p -> p.code().equals(code)).findFirst()
                .map(p -> p.defaultValue() == null ? 1.0 : p.defaultValue()).orElse(1.0);
    }

    private double parameterValue(Bom bom, String code) {
        Bom.Parameter p = bom.parameters().stream().filter(x -> x.code().equals(code)).findFirst()
                .orElseThrow(() -> new ValidationError("Il parametro " + code + " non è definito in " + bom.item()));
        Double value = config.parameters().containsKey(code) ? config.parameters().get(code) : p.defaultValue();
        String label = code + (p.description() == null ? "" : " (" + p.description() + ")");
        if (value == null) {
            throw new ValidationError("Indica il valore di " + label);
        }
        if (value <= 0) {
            throw new ValidationError(label + " deve essere maggiore di zero");
        }
        if (p.minValue() != null && value < p.minValue()) {
            throw new ValidationError(label + " vale almeno " + number(p.minValue()));
        }
        if (p.maxValue() != null && value > p.maxValue()) {
            throw new ValidationError(label + " vale al massimo " + number(p.maxValue()));
        }
        description.add(code + " = " + number(value) + (p.uom() == null ? "" : " " + p.uom().toUpperCase()));
        return value;
    }

    /** Scelte che non corrispondono a nessuna riga condizionata incontrata: opzioni vecchie. */
    void verifyChoices() {
        Set<UUID> all = new HashSet<>(config.chosen());
        all.addAll(config.excluded());
        all.removeAll(seenConditioned);
        if (!all.isEmpty()) {
            throw new ValidationError("Scelte non valide per questa distinta: ricarica le opzioni");
        }
    }

    /** Forma leggibile: "COLORE: BLU; con TETTO; L = 2 M". */
    String description() {
        return String.join("; ", description);
    }

    static String number(double value) {
        DecimalFormat f = new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(Locale.ITALY));
        return f.format(BigDecimal.valueOf(value));
    }
}
