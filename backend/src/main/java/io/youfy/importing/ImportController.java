package io.youfy.importing;

import io.youfy.history.History;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

@RestController
@RequestMapping("/api/v1/imports")
class ImportController {
    private static final int MAX_BODY = 256 * 1024;
    private final ImportSessions sessions;
    private final ImportSource source;
    private final History history;
    private final JsonMapper mapper = JsonMapper.builder().build();

    ImportController(ImportSessions sessions, ImportSource source, History history) {
        this.sessions = sessions;
        this.source = source;
        this.history = history;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(HttpServletRequest request) throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) return problem(413, "REQUEST_TOO_LARGE", "O lote excede o limite.");
        List<String> urls = new ArrayList<>();
        try {
            var root = mapper.readTree(body);
            var list = root.path("urls");
            if (!root.isObject() || root.size() != 1 || !list.isArray() || list.isEmpty() || list.size() > 100) {
                return invalid();
            }
            for (var item : list) {
                if (!item.isString() || item.asString().length() > 2048) return invalid();
                urls.add(item.asString());
            }
        } catch (RuntimeException e) { return invalid(); }
        try { return ResponseEntity.accepted().body(sessions.create(urls)); }
        catch (RejectedExecutionException e) {
            return problem(503, "IMPORT_BUSY", "Limite de importações atingido. Tente novamente mais tarde.");
        }
    }

    @GetMapping("/{id}")
    ResponseEntity<?> get(@PathVariable UUID id) {
        var snapshot = sessions.find(id);
        if (snapshot == null) return missing();
        var ids = snapshot.items().stream().map(ImportSessions.Item::videoId).filter(java.util.Objects::nonNull).distinct().toList();
        var converted = history.previouslyConverted(ids);
        var items = snapshot.items().stream()
            .map(item -> item.videoId() != null && converted.contains(item.videoId()) ? item.markPreviouslyConverted() : item).toList();
        return ResponseEntity.ok(new ImportSessions.Snapshot(snapshot.id(), snapshot.status(), items));
    }

    @GetMapping("/items/{id}/thumbnail")
    ResponseEntity<?> thumbnail(@PathVariable UUID id) {
        var uri = sessions.image(id);
        if (uri == null) return missing();
        try {
            var thumbnail = source.thumbnail(uri);
            return thumbnail == null ? missing() : ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(thumbnail.contentType()))
                .header("X-Content-Type-Options", "nosniff").body(thumbnail.bytes());
        } catch (Exception e) { return missing(); }
    }

    private static ResponseEntity<?> missing() { return problem(404, "NOT_FOUND", "Prévia indisponível ou expirada."); }
    private static ResponseEntity<?> invalid() { return problem(400, "INVALID_REQUEST", "Envie de 1 a 100 URLs de até 2.048 caracteres."); }

    private record Problem(int status, String code, String detail) {}
    private static ResponseEntity<?> problem(int status, String code, String detail) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(new Problem(status, code, detail));
    }
}
