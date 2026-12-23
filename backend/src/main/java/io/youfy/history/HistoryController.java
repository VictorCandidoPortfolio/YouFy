package io.youfy.history;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.youfy.storage.StoragePaths;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/history")
class HistoryController {
    private static final Set<String> STATES = Set.of("PENDING", "PROCESSING", "COMPLETED", "FAILED", "CANCELLED");
    private static final java.time.format.DateTimeFormatter DATE_KEY = new DateTimeFormatterBuilder().appendInstant(9).toFormatter();
    private final History history;
    private final JsonMapper json = JsonMapper.builder().build();
    record Page(List<Entry> items, long total) {}
    record Problem(int status, String code, String detail) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Entry(UUID id, UUID taskId, String sourceUrl, String title, String createdAt, JsonNode configuration,
                 String status, UUID fileId, String filePath, boolean fileAvailable) {}

    HistoryController(History history) { this.history = history; }

    @GetMapping
    ResponseEntity<?> find(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) String status,
                           @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                           @RequestParam(defaultValue = "0") String page, @RequestParam(defaultValue = "20") String size) {
        History.Filter filter;
        try {
            int index = Integer.parseInt(page);
            int limit = Integer.parseInt(size);
            String start = dateKey(from);
            String end = dateKey(to);
            if (q.length() > 200 || index < 0 || limit < 1 || limit > 100 || (status != null && !STATES.contains(status))
                || (start != null && end != null && start.compareTo(end) > 0)) throw new IllegalArgumentException();
            filter = new History.Filter(q.strip(), status, start, end, limit, (long) index * limit);
        } catch (IllegalArgumentException | DateTimeParseException error) {
            return problem(400, "INVALID_HISTORY_FILTER", "Revise a pesquisa, o estado, as datas e a paginação.");
        }
        var result = history.search(filter);
        return ResponseEntity.ok(new Page(result.rows().stream().map(this::entry).toList(), result.total()));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<?> hide(@PathVariable String id) {
        UUID key;
        try {
            key = UUID.fromString(id);
            if (!key.toString().equalsIgnoreCase(id)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException error) {
            return problem(400, "INVALID_HISTORY_ID", "O identificador do registro é inválido.");
        }
        return history.hide(key) ? ResponseEntity.noContent().build()
            : problem(404, "HISTORY_NOT_FOUND", "Registro de histórico não encontrado.");
    }

    private Entry entry(HistoryRepository.Row row) {
        var input = json.readTree(row.configuration());
        var configuration = json.createObjectNode();
        configuration.put("quality", row.quality());
        var metadata = configuration.putObject("metadata");
        for (String field : List.of("title", "artist", "album", "genre", "year", "trackNumber")) {
            var value = input.path("metadata").path(field);
            if (value.isString() || value.isIntegralNumber()) metadata.set(field, value);
        }
        configuration.put("organizeByArtistAlbum", input.path("organizeByArtistAlbum").asBoolean());
        for (String field : List.of("startMs", "endMs", "coverSource", "fileName")) {
            if (input.has(field)) configuration.set(field, input.path(field));
        }
        if (input.path("storagePath").isString()) configuration.put("destinationDisplayPath", input.path("storagePath").asString());
        boolean available = row.path() != null && StoragePaths.resultAvailable(Path.of(row.path()), row.size(), row.identity());
        return new Entry(row.task(), row.task(), row.source(), row.title(), row.created(), configuration,
            row.status(), row.file(), row.path(), available);
    }

    private static String dateKey(String value) {
        if (value == null) return null;
        if (value.length() > 40) throw new IllegalArgumentException();
        String utc = DATE_KEY.format(Instant.parse(value));
        if (utc.length() != 30) throw new IllegalArgumentException();
        return utc.substring(0, utc.length() - 1);
    }

    private static ResponseEntity<Problem> problem(int status, String code, String detail) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(new Problem(status, code, detail));
    }
}
