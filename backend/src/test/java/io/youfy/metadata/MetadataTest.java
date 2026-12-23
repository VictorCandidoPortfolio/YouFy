package io.youfy.metadata;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class MetadataTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test void keepsAbsentFieldsAbsentAndMapsId3Names() {
        assertEquals(java.util.Map.of("title", "Título", "date", "2024", "track", "2"),
            AudioMetadata.parse(json.readTree("""
                {"title":"Título","artist":"","year":2024,"trackNumber":2}
                """)).tags());
    }

    @Test void identifiesInvalidFields() {
        for (String[] invalid : new String[][]{{"year", "0"}, {"trackNumber", "2.5"}, {"album", "false"}}) {
            var input = json.readTree("{\"" + invalid[0] + "\":" + invalid[1] + "}");
            assertEquals("INVALID_METADATA_" + invalid[0], assertThrows(IllegalArgumentException.class,
                () -> AudioMetadata.parse(input)).getMessage());
        }
    }
}
