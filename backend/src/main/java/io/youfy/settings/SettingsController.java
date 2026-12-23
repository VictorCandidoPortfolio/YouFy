package io.youfy.settings;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/settings")
class SettingsController {
    private final Settings settings;
    private final JsonMapper json = JsonMapper.builder().build();
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record View(int quality, int maxConcurrent, String destinationDisplayPath) {}
    record Problem(int status, String code, String detail, String field) {}

    SettingsController(Settings settings) { this.settings = settings; }

    @GetMapping View get() { return view(settings.current()); }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> put(HttpServletRequest request) throws IOException {
        byte[] bytes = request.getInputStream().readNBytes(4097);
        if (bytes.length > 4096) return problem(413, "REQUEST_TOO_LARGE", "O corpo das preferências excede o limite.", null);
        try {
            var body = json.readTree(bytes);
            if (!body.isObject()) return problem(400, "INVALID_SETTINGS", "Informe um objeto de preferências.", null);
            var quality = body.path("quality");
            var limit = body.path("maxConcurrent");
            var grant = body.path("destinationGrantId");
            if (!quality.isIntegralNumber() || !quality.canConvertToInt() || !Set.of(128,192,256,320).contains(quality.asInt())) {
                return problem(400, "INVALID_QUALITY", "Escolha uma qualidade válida.", "quality");
            }
            if (!limit.isIntegralNumber() || !limit.canConvertToInt() || limit.asInt() < 1 || limit.asInt() > Settings.MAX_CONCURRENT) {
                return problem(400, "INVALID_CONCURRENCY", "Use um número inteiro de 1 a 4.", "maxConcurrent");
            }
            if (!grant.isMissingNode() && !grant.isString()) throw new IllegalArgumentException("DESTINATION_UNAVAILABLE");
            return ResponseEntity.ok(view(settings.save(quality.asInt(), limit.asInt(), grant.asString(null))));
        } catch (tools.jackson.core.JacksonException error) {
            return problem(400, "INVALID_SETTINGS", "O corpo das preferências é inválido.", null);
        } catch (IllegalArgumentException error) {
            return problem(400, "DESTINATION_UNAVAILABLE", "Escolha novamente uma pasta de destino válida.", "destinationGrantId");
        }
    }

    private static View view(Settings.Preferences prefs) {
        return new View(prefs.quality(), prefs.maxConcurrent(), prefs.destination() == null ? null : prefs.destination().path().toString());
    }

    private static ResponseEntity<Problem> problem(int status, String code, String detail, String field) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(new Problem(status, code, detail, field));
    }
}
