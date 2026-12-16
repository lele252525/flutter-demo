/*
 * Tradotto da ERPNext (erpnext/stock/doctype/item_attribute/item_attribute.py: validate_numeric,
 * validate_duplication, validate_exising_items; erpnext/controllers/item_variant.py:
 * validate_item_attribute_value, validate_is_incremental).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java/SQL.
 */
package it.appnegozi.shop.erp.stock.variant;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Attributi delle varianti: Taglia (S, M, L), Colore (Nero, Blu), Diottria (da -6 a +6 a passi di 0,25). */
@Service
public class ItemAttributeService {

    public record Value(String attributeValue, String abbr) {
    }

    public record ItemAttribute(String name, boolean numericValues, Double fromRange, Double toRange, Double increment,
                                List<Value> values) {
        public List<Value> valuesOrEmpty() {
            return values == null ? List.of() : values;
        }
    }

    private final JdbcClient jdbc;

    public ItemAttributeService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<ItemAttribute> list() {
        return jdbc.sql("select name from item_attribute order by name").query(String.class).list().stream()
                .map(this::get).toList();
    }

    public Optional<ItemAttribute> find(String name) {
        return jdbc.sql("""
                        select name, numeric_values, from_range::float8, to_range::float8, increment::float8
                        from item_attribute where name = :n""")
                .param("n", name)
                .query((rs, n) -> new ItemAttribute(rs.getString(1), rs.getBoolean(2), (Double) rs.getObject(3),
                        (Double) rs.getObject(4), (Double) rs.getObject(5), values(rs.getString(1))))
                .optional();
    }

    public ItemAttribute get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Attributo", name));
    }

    private List<Value> values(String attribute) {
        return jdbc.sql("select attribute_value, abbr from item_attribute_value where parent = :p order by idx")
                .param("p", attribute).query(Value.class).list();
    }

    /** Crea o aggiorna un attributo con i suoi valori. */
    @Transactional
    public ItemAttribute save(ItemAttribute form) {
        if (form.name() == null || form.name().isBlank()) {
            throw new ValidationError("Il nome dell'attributo è obbligatorio");
        }
        String name = form.name().strip();
        List<Value> values = new ArrayList<>();
        if (form.numericValues()) {
            // validate_numeric
            if (form.fromRange() == null || form.toRange() == null || form.increment() == null) {
                throw new ValidationError("Per un attributo numerico indica da, a e passo");
            }
            if (form.increment() <= 0) {
                throw new ValidationError("Il passo deve essere maggiore di zero");
            }
            if (form.toRange() < form.fromRange()) {
                throw new ValidationError("Il valore finale deve essere maggiore di quello iniziale");
            }
        } else {
            // validate_duplication: valori e sigle unici
            Set<String> seenValues = new HashSet<>();
            Set<String> seenAbbr = new HashSet<>();
            for (Value v : form.valuesOrEmpty()) {
                if (v == null || v.attributeValue() == null || v.attributeValue().isBlank()) continue;
                String value = v.attributeValue().strip();
                String abbr = v.abbr() == null || v.abbr().isBlank() ? value.toUpperCase() : v.abbr().strip();
                if (!seenValues.add(value.toLowerCase())) {
                    throw new ValidationError("Il valore " + value + " compare più volte");
                }
                if (!seenAbbr.add(abbr.toLowerCase())) {
                    throw new ValidationError("La sigla " + abbr + " compare più volte");
                }
                values.add(new Value(value, abbr));
            }
            if (values.isEmpty()) {
                throw new ValidationError("Indica almeno un valore per l'attributo " + name);
            }
            // validate_exising_items: non si toglie un valore usato da una variante
            if (find(name).isPresent()) {
                for (String used : usedValues(name)) {
                    if (values.stream().noneMatch(v -> v.attributeValue().equals(used))) {
                        throw new ValidationError("Il valore " + used + " è usato da alcune varianti: non si può togliere");
                    }
                }
            }
        }
        jdbc.sql("""
                        insert into item_attribute (name, numeric_values, from_range, to_range, increment)
                        values (:n, :num, :from, :to, :inc)
                        on conflict (name) do update set numeric_values = excluded.numeric_values,
                            from_range = excluded.from_range, to_range = excluded.to_range, increment = excluded.increment""")
                .param("n", name).param("num", form.numericValues())
                .param("from", form.numericValues() ? form.fromRange() : null)
                .param("to", form.numericValues() ? form.toRange() : null)
                .param("inc", form.numericValues() ? form.increment() : null)
                .update();
        jdbc.sql("delete from item_attribute_value where parent = :n").param("n", name).update();
        int idx = 1;
        for (Value v : values) {
            jdbc.sql("insert into item_attribute_value (parent, idx, attribute_value, abbr) values (:p, :i, :v, :a)")
                    .param("p", name).param("i", idx++).param("v", v.attributeValue()).param("a", v.abbr()).update();
        }
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        get(name);
        boolean used = jdbc.sql("select exists (select 1 from item_variant_attribute where attribute = :n)")
                .param("n", name).query(Boolean.class).single();
        if (used) {
            throw new ValidationError("L'attributo " + name + " è usato da alcuni articoli: non si può eliminare");
        }
        jdbc.sql("delete from item_attribute where name = :n").param("n", name).update();
    }

    private List<String> usedValues(String attribute) {
        return jdbc.sql("select distinct attribute_value from item_variant_attribute where attribute = :a"
                        + " and attribute_value is not null")
                .param("a", attribute).query(String.class).list();
    }

    /**
     * {@code validate_item_attribute_value} / {@code validate_is_incremental}: il valore deve
     * essere tra quelli dell'attributo o, se numerico, nell'intervallo e sul passo.
     * Restituisce il valore normalizzato.
     */
    public String validateValue(String attribute, String value) {
        ItemAttribute attr = get(attribute);
        if (value == null || value.isBlank()) {
            throw new ValidationError("Manca il valore di " + attribute);
        }
        String v = value.strip();
        if (attr.numericValues()) {
            BigDecimal number;
            try {
                number = new BigDecimal(v.replace(',', '.'));
            } catch (NumberFormatException e) {
                throw new ValidationError("Il valore di " + attribute + " deve essere un numero: " + v);
            }
            BigDecimal from = BigDecimal.valueOf(attr.fromRange());
            BigDecimal to = BigDecimal.valueOf(attr.toRange());
            BigDecimal step = BigDecimal.valueOf(attr.increment());
            if (number.compareTo(from) < 0 || number.compareTo(to) > 0) {
                throw new ValidationError("Il valore di " + attribute + " deve essere tra " + plain(from) + " e " + plain(to));
            }
            if (number.subtract(from).remainder(step).compareTo(BigDecimal.ZERO) != 0) {
                throw new ValidationError("Il valore di " + attribute + " deve andare a passi di " + plain(step)
                        + " a partire da " + plain(from));
            }
            return plain(number);
        }
        return attr.valuesOrEmpty().stream().filter(x -> x.attributeValue().equalsIgnoreCase(v)).findFirst()
                .map(Value::attributeValue)
                .orElseThrow(() -> new ValidationError(v + " non è un valore di " + attribute));
    }

    /** Sigla del valore nel codice della variante (il numero stesso per gli attributi numerici). */
    public String abbr(String attribute, String value) {
        ItemAttribute attr = get(attribute);
        if (attr.numericValues()) {
            return value;
        }
        return attr.valuesOrEmpty().stream().filter(x -> x.attributeValue().equals(value)).findFirst()
                .map(Value::abbr).orElse(value);
    }

    private static String plain(BigDecimal d) {
        return d.stripTrailingZeros().toPlainString();
    }
}
