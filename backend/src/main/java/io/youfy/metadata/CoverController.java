package io.youfy.metadata;

import io.youfy.importing.AudioSource;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
class CoverController {
    private final Covers covers;
    private final AudioSource sources;
    private final Semaphore slot = new Semaphore(1);
    record Cover(UUID id) {}
    record Problem(int status, String code, String detail) {}

    CoverController(Covers covers, AudioSource sources) { this.covers = covers; this.sources = sources; }

    @PostMapping(path = "/api/v1/covers", params = "!importItemId", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    ResponseEntity<?> upload(HttpServletRequest request) {
        return prepare(null, () -> request.getInputStream().readNBytes(Covers.MAX_BYTES + 1));
    }

    @PostMapping(path = "/api/v1/covers", params = "importItemId")
    ResponseEntity<?> original(@RequestParam UUID importItemId, HttpServletRequest request) {
        if (request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null) {
            return problem(400, "UNEXPECTED_COVER_BODY", "A capa original aceita somente o identificador do item.");
        }
        return prepare(importItemId, () -> sources.originalImage(importItemId));
    }

    private ResponseEntity<?> prepare(UUID original, ImageRead body) {
        if (!slot.tryAcquire()) return problem(503, "COVER_BUSY", "Aguarde a preparação da outra capa.");
        try {
            byte[] bytes = body.read();
            if (bytes == null) return problem(404, "COVER_UNAVAILABLE", "A imagem original está indisponível.");
            if (bytes.length > Covers.MAX_BYTES) return problem(413, "COVER_TOO_LARGE", "Escolha uma imagem de até 10 MiB.");
            return ResponseEntity.status(201).body(new Cover(covers.prepare(bytes, original)));
        } catch (IllegalArgumentException error) {
            if ("COVER_TOO_LARGE".equals(error.getMessage())) return problem(413, "COVER_TOO_LARGE", "A imagem preparada excede 10 MiB.");
            return "COVER_DIMENSIONS".equals(error.getMessage())
                ? problem(400, "COVER_DIMENSIONS", "Escolha uma imagem de até 16 megapixels.")
                : problem(400, "INVALID_COVER_IMAGE", "Escolha uma imagem PNG ou JPEG válida.");
        } catch (IllegalStateException error) {
            return problem(503, "COVER_LIMIT", "Limite de capas preparadas atingido. Tente novamente mais tarde.");
        } catch (Exception error) {
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
            return problem(503, "COVER_UNAVAILABLE", "Não foi possível preparar a capa.");
        } finally { slot.release(); }
    }

    @FunctionalInterface private interface ImageRead { byte[] read() throws Exception; }
    private static ResponseEntity<Problem> problem(int status, String code, String detail) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(new Problem(status, code, detail));
    }
}
