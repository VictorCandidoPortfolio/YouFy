package io.youfy.foundation;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

@RestController
@ConditionalOnWebApplication
class LocalApi implements ErrorController {
    record Readiness(boolean ready, String apiVersion) {}
    record Problem(int status, String code, String detail) {}

    @GetMapping("/api/v1/ready")
    Readiness ready() {
        return new Readiness(true, "1");
    }

    @RequestMapping("/error")
    ResponseEntity<Problem> problem(HttpServletRequest request) {
        Object errorStatus = request.getAttribute("jakarta.servlet.error.status_code");
        int status = errorStatus instanceof Integer value ? value : 500;
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(switch (status) {
                case 400 -> new Problem(status, "INVALID_REQUEST", "Requisição inválida.");
                case 404 -> new Problem(status, "NOT_FOUND", "Recurso não encontrado.");
                case 405 -> new Problem(status, "METHOD_NOT_ALLOWED", "Método não permitido.");
                case 413 -> new Problem(status, "REQUEST_TOO_LARGE", "A requisição excede o limite.");
                default -> new Problem(status, "REQUEST_FAILED", "Não foi possível concluir a requisição.");
            });
    }
}

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication
class LoopbackFilter extends OncePerRequestFilter {
    private static final String ORIGIN = "app://youfy";
    private static final String SESSION_HEADER = "X-YouFy-Session";
    private final LoopbackCredentials credentials;
    private final JsonMapper json = JsonMapper.builder().build();

    LoopbackFilter(LoopbackCredentials credentials) {
        this.credentials = credentials;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        List<String> origins = headers(request, "Origin");
        boolean renderer = origins.equals(List.of(ORIGIN));
        if (!headers(request, "Host").equals(List.of("127.0.0.1:" + request.getLocalPort())) ||
            (!origins.isEmpty() && !renderer)) {
            reject(response, 403, "ACCESS_DENIED", "Acesso local negado.");
            return;
        }
        response.setHeader("Cache-Control", "no-store");
        if (renderer) {
            response.setHeader("Access-Control-Allow-Origin", ORIGIN);
            response.setHeader("Vary", "Origin");
            if ("OPTIONS".equals(request.getMethod())) {
                preflight(request, response);
                return;
            }
        }
        List<String> tokens = headers(request, SESSION_HEADER);
        if (tokens.size() != 1 || !credentials.matches(tokens.getFirst(), renderer)) {
            reject(response, 403, "ACCESS_DENIED", "Acesso local negado.");
            return;
        }
        boolean jsonUpload = ("POST".equals(request.getMethod()) && acceptsBody(request))
            || ("PUT".equals(request.getMethod()) && "/api/v1/settings".equals(request.getRequestURI()));
        if (!jsonUpload && (request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null)) {
            reject(response, 413, "REQUEST_TOO_LARGE", "A requisição não aceita conteúdo.");
            return;
        }
        chain.doFilter(request, response);
    }

    private void preflight(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getRequestURI();
        boolean post = (acceptsBody(request) || path.equals("/api/v1/covers") || path.matches("/api/v1/tasks/[0-9a-fA-F-]{36}/(?:cancel|retry)"))
            && headers(request, "Access-Control-Request-Method").equals(List.of("POST"));
        boolean delete = path.matches("/api/v1/history/[0-9a-fA-F-]{36}")
            && headers(request, "Access-Control-Request-Method").equals(List.of("DELETE"));
        boolean put = path.equals("/api/v1/settings") && headers(request, "Access-Control-Request-Method").equals(List.of("PUT"));
        var permittedHeaders = new java.util.HashSet<>(java.util.Set.of("x-youfy-session"));
        if ((post && acceptsBody(request)) || put) permittedHeaders.add("content-type");
        if (post && "/api/v1/tasks".equals(path)) permittedHeaders.add("idempotency-key");
        var requestedHeaders = headers(request, "Access-Control-Request-Headers").stream()
            .flatMap(header -> java.util.Arrays.stream(header.split(",")))
            .map(header -> header.strip().toLowerCase(java.util.Locale.ROOT))
            .collect(java.util.stream.Collectors.toSet());
        if ((!post && !delete && !put && !headers(request, "Access-Control-Request-Method").equals(List.of("GET"))) ||
            !requestedHeaders.equals(permittedHeaders)) {
            reject(response, 403, "ACCESS_DENIED", "Acesso local negado.");
            return;
        }
        response.setHeader("Access-Control-Allow-Methods", post ? "POST" : delete ? "DELETE" : put ? "PUT" : "GET");
        response.setHeader("Access-Control-Allow-Headers", String.join(", ", permittedHeaders));
        response.setStatus(204);
    }

    private static List<String> headers(HttpServletRequest request, String name) {
        return Collections.list(request.getHeaders(name));
    }

    private static boolean acceptsBody(HttpServletRequest request) {
        if ("/api/v1/covers".equals(request.getRequestURI())) return request.getQueryString() == null;
        return java.util.Set.of("/api/v1/imports", "/api/v1/tasks/preview", "/api/v1/tasks", "/api/v1/exports/zip").contains(request.getRequestURI());
    }

    private void reject(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json.writeValueAsString(new LocalApi.Problem(status, code, message)));
    }
}
