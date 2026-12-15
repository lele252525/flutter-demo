package it.appnegozi.shop.catalog;

import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * Converte i testi in più lingue tra Java e le colonne jsonb di Postgres.
 * Es. Map {it=Occhiali, en=Glasses} ⇄ '{"it":"Occhiali","en":"Glasses"}'.
 */
@Component
public class LocalizedText {

    private static final TypeReference<Map<String, String>> MAP = new TypeReference<>() {
    };

    private final JsonMapper jsonMapper;

    public LocalizedText(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public Map<String, String> read(String json) {
        return json == null ? Map.of() : jsonMapper.readValue(json, MAP);
    }

    public String write(Map<String, String> text) {
        return jsonMapper.writeValueAsString(text == null ? Map.of() : text);
    }
}
