package io.youfy.metadata;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

public record AudioMetadata(Map<String, String> tags) {
    public static AudioMetadata parse(JsonNode metadata) {
        if (!metadata.isObject()) throw new IllegalArgumentException("INVALID_CONFIGURATION");
        var tags = new LinkedHashMap<String, String>();
        for (String field : List.of("title", "artist", "album", "genre")) {
            if (!metadata.has(field)) continue;
            var value = metadata.path(field);
            if (!value.isString() || value.asString().length() > 2048 || value.asString().matches("(?s).*\\p{Cntrl}.*")) {
                throw invalid(field);
            }
            if (!value.asString().isBlank()) tags.put(field, value.asString().strip());
        }
        number(metadata, tags, "year", "date", 9999);
        number(metadata, tags, "trackNumber", "track", Integer.MAX_VALUE);
        return new AudioMetadata(Map.copyOf(tags));
    }

    private static void number(JsonNode metadata, Map<String, String> tags, String field, String tag, int maximum) {
        if (!metadata.has(field)) return;
        var value = metadata.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < 1 || value.asInt() > maximum) throw invalid(field);
        tags.put(tag, Integer.toString(value.asInt()));
    }

    private static IllegalArgumentException invalid(String field) {
        return new IllegalArgumentException("INVALID_METADATA_" + field);
    }
}
