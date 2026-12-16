/*
 * Tradotto da ERPNext (erpnext/controllers/item_variant.py: get_variant, create_variant,
 * enqueue_multiple_variant_creation / create_multiple_variants, generate_keyed_value_combinations,
 * make_variant_item_code, copy_attributes_to_variant).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: traduzione in Java; nome della variante con i valori ("Maglia - M - Blu")
 * invece delle sigle; creazione immediata invece che in coda.
 */
package it.appnegozi.shop.erp.stock.variant;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.stock.item.Item;
import it.appnegozi.shop.erp.stock.item.ItemRepository;
import it.appnegozi.shop.erp.stock.item.ItemService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Varianti di un modello: dalla "Maglia basic" con Taglia (S, M, L) e Colore
 * (Nero, Blu) nascono sei articoli veri, ognuno con la sua giacenza e i suoi
 * codici a barre. Il modello non si movimenta: tiene i dati comuni.
 */
@Service
public class ItemVariantService {

    /** Esito della creazione: varianti create e combinazioni che esistevano già. */
    public record Result(List<String> created, List<String> existing) {
    }

    private final ItemService items;
    private final ItemRepository repository;
    private final ItemAttributeService attributes;

    public ItemVariantService(ItemService items, ItemRepository repository, ItemAttributeService attributes) {
        this.items = items;
        this.repository = repository;
        this.attributes = attributes;
    }

    /**
     * {@code create_multiple_variants}: tutte le combinazioni dei valori scelti per ogni
     * attributo del modello (ogni attributo deve avere almeno un valore).
     */
    @Transactional
    public Result createVariants(String templateCode, Map<String, List<String>> chosen, String owner) {
        Item template = items.get(templateCode);
        if (!template.template()) {
            throw new ValidationError(templateCode + " non è un modello con varianti");
        }
        Map<String, List<String>> values = new LinkedHashMap<>();
        for (Item.VariantAttribute ta : template.attributesOrEmpty()) {
            List<String> picked = chosen == null ? null : chosen.get(ta.attribute());
            if (picked == null || picked.stream().allMatch(v -> v == null || v.isBlank())) {
                throw new ValidationError("Scegli almeno un valore di " + ta.attribute());
            }
            List<String> normalized = new ArrayList<>();
            for (String v : picked) {
                if (v == null || v.isBlank()) continue;
                String value = attributes.validateValue(ta.attribute(), v);
                if (!normalized.contains(value)) normalized.add(value);
            }
            values.put(ta.attribute(), normalized);
        }
        int combinations = values.values().stream().mapToInt(List::size).reduce(1, (a, b) -> a * b);
        if (combinations > 500) {
            throw new ValidationError("Troppe combinazioni (" + combinations + "): al massimo 500 varianti per volta");
        }

        List<String> created = new ArrayList<>();
        List<String> existing = new ArrayList<>();
        for (List<Item.VariantAttribute> combo : combinations(values)) {
            var already = repository.variantWith(templateCode, combo, null);
            if (already.isPresent()) {
                existing.add(already.get());
                continue;
            }
            created.add(createVariant(template, combo, owner).itemCode());
        }
        return new Result(created, existing);
    }

    /** {@code create_variant} + {@code make_variant_item_code}: MAGLIA-M-BLU, "Maglia basic - M - Blu". */
    private Item createVariant(Item template, List<Item.VariantAttribute> combo, String owner) {
        StringBuilder code = new StringBuilder(template.itemCode());
        StringBuilder name = new StringBuilder(template.itemName());
        for (Item.VariantAttribute a : combo) {
            code.append('-').append(attributes.abbr(a.attribute(), a.attributeValue()));
            name.append(" - ").append(a.attributeValue());
        }
        String variantCode = code.toString();
        if (repository.find(variantCode).isPresent()) {
            throw new ValidationError("Esiste già un articolo con codice " + variantCode
                    + ": cambia la sigla di uno dei valori");
        }
        String variantName = name.length() > 140 ? name.substring(0, 140) : name.toString();
        return items.create(template.asVariant(variantCode, variantName, combo, List.of()), owner);
    }

    /** {@code generate_keyed_value_combinations}: prodotto cartesiano nell'ordine degli attributi. */
    static List<List<Item.VariantAttribute>> combinations(Map<String, List<String>> values) {
        List<List<Item.VariantAttribute>> result = new ArrayList<>();
        result.add(List.of());
        for (var entry : values.entrySet()) {
            List<List<Item.VariantAttribute>> next = new ArrayList<>();
            for (List<Item.VariantAttribute> partial : result) {
                for (String value : entry.getValue()) {
                    List<Item.VariantAttribute> combo = new ArrayList<>(partial);
                    combo.add(new Item.VariantAttribute(entry.getKey(), value));
                    next.add(combo);
                }
            }
            result = next;
        }
        return result;
    }
}
