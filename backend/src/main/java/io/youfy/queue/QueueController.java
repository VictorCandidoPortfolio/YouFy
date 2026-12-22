package io.youfy.queue;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.RejectedExecutionException;

@RestController
class QueueController {
    private static final int BODY_LIMIT = 256 * 1024;
    private final ConversionQueue queue;
    private final JsonMapper json = JsonMapper.builder().build();
    QueueController(ConversionQueue queue) { this.queue = queue; }

    @GetMapping("/api/v1/tasks")
    ConversionQueue.Snapshot snapshot() { return queue.snapshot(); }

    @GetMapping(path = "/api/v1/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter events() { return queue.subscribe(); }

    @PostMapping(path = "/api/v1/tasks", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> enqueue(@RequestHeader("Idempotency-Key") String key, HttpServletRequest request) throws IOException {
        byte[] bytes = request.getInputStream().readNBytes(BODY_LIMIT + 1);
        if (bytes.length > BODY_LIMIT) return problem(413, "REQUEST_TOO_LARGE", "O lote excede o limite.");
        UUID idempotency;
        tools.jackson.databind.JsonNode batch;
        var ids = new ArrayList<UUID>();
        try {
            idempotency = requiredUuid(key);
            batch = json.readTree(bytes);
            var items = batch.path("items");
            if (!batch.isObject() || batch.size() != 1 || !items.isArray() || items.isEmpty() || items.size() > 1000) return invalid();
            for (var item : items) ids.add(requiredUuid(item.path("importItemId").asString()));
        } catch (RuntimeException e) { return invalid(); }
        return ResponseEntity.accepted().body(queue.enqueue(idempotency, batch, ids));
    }

    @PostMapping("/api/v1/tasks/{id}/cancel")
    QueueRepository.Task cancel(@PathVariable UUID id) { return queue.cancel(id); }

    @PostMapping("/api/v1/tasks/{id}/retry")
    ResponseEntity<QueueRepository.Task> retry(@PathVariable UUID id) {
        return ResponseEntity.accepted().body(queue.retry(id));
    }

    @ExceptionHandler(ConversionQueue.Conflict.class)
    ResponseEntity<Problem> conflict() { return problem(409, "QUEUE_CONFLICT", "A operação conflita com o estado atual."); }
    @ExceptionHandler(ConversionQueue.Missing.class)
    ResponseEntity<Problem> missing() { return problem(404, "NOT_FOUND", "Tarefa não encontrada."); }
    @ExceptionHandler(RejectedExecutionException.class)
    ResponseEntity<Problem> full() { return problem(503, "QUEUE_BUSY", "O limite da sessão foi atingido."); }

    private static UUID requiredUuid(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException();
        return id;
    }
    private static ResponseEntity<Problem> invalid() { return problem(400, "INVALID_REQUEST", "Lote ou chave de envio inválida."); }
    private record Problem(int status, String code, String detail) {}
    private static ResponseEntity<Problem> problem(int status, String code, String detail) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(new Problem(status, code, detail));
    }
}
