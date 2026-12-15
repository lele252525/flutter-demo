package it.appnegozi.shop.catalog;

import java.util.Map;
import java.util.UUID;

public record Category(UUID id, Map<String, String> name, int position) {
}
