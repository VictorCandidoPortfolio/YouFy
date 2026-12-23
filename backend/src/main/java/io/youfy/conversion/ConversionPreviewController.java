package io.youfy.conversion;

import io.youfy.importing.AudioSource;
import io.youfy.metadata.AudioMetadata;
import io.youfy.metadata.Covers;
import io.youfy.settings.Settings;
import io.youfy.storage.Publications;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.*;

@RestController
public class ConversionPreviewController {
    private static final int BODY_LIMIT = 256 * 1024;
    private final AudioSource sources;
    private final Publications publications;
    private final Covers covers;
    private final Settings settings;
    private final JsonMapper mapper = JsonMapper.builder().build();

    ConversionPreviewController(AudioSource sources, Publications publications, Covers covers, Settings settings) {
        this.sources = sources;
        this.publications = publications;
        this.covers = covers;
        this.settings = settings;
    }

    record Validation(UUID importItemId, List<String> errors, List<String> warnings) {}
    record Preview(List<Validation> items) {}
    record Problem(int status, String code, String detail) {}

    @PostMapping(path = "/api/v1/tasks/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> preview(HttpServletRequest request) throws IOException {
        byte[] bytes = request.getInputStream().readNBytes(BODY_LIMIT + 1);
        if (bytes.length > BODY_LIMIT) return bad(413, "REQUEST_TOO_LARGE", "O lote excede o limite.");
        try {
            var root = mapper.readTree(bytes);
            var items = root.path("items");
            if (!root.isObject() || root.size() != 1 || !items.isArray() || items.isEmpty() || items.size() > 1000) return invalid();
            var validations = new ArrayList<Validation>();
            var seen = new HashSet<UUID>();
            var preferences = settings.current();
            for (var item : items) {
                String rawId = item.path("importItemId").asString();
                UUID id = UUID.fromString(rawId);
                if (!id.toString().equalsIgnoreCase(rawId)) return invalid();
                validations.add(seen.add(id) ? validate(id, item, preferences) : failed(id, "DUPLICATE_ITEM"));
            }
            return ResponseEntity.ok(new Preview(List.copyOf(validations)));
        } catch (RuntimeException e) { return invalid(); }
    }

    private Validation validate(UUID id, JsonNode data, Settings.Preferences preferences) {
        var item = sources.find(id);
        if (item.isEmpty()) return failed(id, "IMPORT_ITEM_UNAVAILABLE");
        try {
            var input = item.orElseThrow();
            var options = options(data, input, preferences.quality());
            AudioMetadata.parse(data.path("metadata"));
            covers.validate(data, id);
            if (data.has("destinationGrantId") || data.has("fileName") || preferences.destination() != null) {
                publications.configuration(data, input.title(), input.videoId(), preferences.destination());
            }
            return new Validation(id, List.of(), List.of(options.warning(input.audioBitrate())));
        } catch (IllegalArgumentException e) { return failed(id, e.getMessage()); }
    }

    public static ConversionOptions options(JsonNode data, AudioSource.Item input, int defaultQuality) {
        var quality = data.path("quality");
        if (!quality.isMissingNode() && (!quality.isIntegralNumber() || !quality.canConvertToInt())) throw new IllegalArgumentException("INVALID_QUALITY");
        if (!data.path("metadata").isObject() || !data.path("organizeByArtistAlbum").isBoolean()
            || (data.has("qualityWarningAcknowledged") && !data.path("qualityWarningAcknowledged").isBoolean())) {
            throw new IllegalArgumentException("INVALID_CONFIGURATION");
        }
        return new ConversionOptions(quality.asInt(defaultQuality), millis(data, "startMs"), millis(data, "endMs"), input.durationMs());
    }

    private static Long millis(JsonNode data, String key) {
        if (!data.has(key)) return null;
        var value = data.path(key);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) throw new IllegalArgumentException("INVALID_RANGE");
        return value.asLong();
    }

    private static Validation failed(UUID id, String code) { return new Validation(id, List.of(code), List.of()); }
    private static ResponseEntity<?> invalid() { return bad(400, "INVALID_REQUEST", "Informe um lote com identificadores válidos."); }
    private static ResponseEntity<?> bad(int status, String code, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(new Problem(status, code, message));
    }
}
