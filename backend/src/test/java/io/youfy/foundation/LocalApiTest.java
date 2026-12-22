package io.youfy.foundation;

import io.youfy.YouFyApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;

import java.net.URI;
import java.net.http.*;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LocalApiTest {
    @TempDir Path folder;

    @Test
    void authorizesOnlyTheMatchingLocalCapability() throws Exception {
        var credentials = new LoopbackCredentials("c".repeat(64), "a".repeat(64));
        try (var context = (ServletWebServerApplicationContext) new SpringApplicationBuilder(YouFyApplication.class)
            .initializers(ctx -> ctx.getBeanFactory().registerSingleton("loopbackCredentials", credentials))
            .profiles("development").run("--youfy.data-dir=" + folder)) {
            int port = context.getWebServer().getPort();
            URI uri = URI.create("http://127.0.0.1:" + port + "/api/v1/ready");
            try (var client = HttpClient.newHttpClient()) {
                assertEquals(200, send(client, uri, credentials.control(), null).statusCode());
                var docs = send(client, uri.resolve("/v3/api-docs"), credentials.control(), null);
                assertEquals(200, docs.statusCode());
                assertTrue(docs.body().contains("/api/v1/ready"));
                var renderer = send(client, uri, credentials.session(), "app://youfy");
                assertEquals(200, renderer.statusCode());
                assertEquals("app://youfy", renderer.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
                assertEquals(403, send(client, uri, credentials.session(), null).statusCode());
                assertEquals(403, send(client, uri, credentials.control(), "app://youfy").statusCode());
                assertEquals(403, send(client, uri, credentials.session(), "https://example.invalid").statusCode());
                assertEquals(403, send(client, uri, "invalid", null).statusCode());
                assertEquals(403, send(client, URI.create("http://localhost:" + port + "/api/v1/ready"),
                    credentials.control(), null).statusCode());
                var preflight = HttpRequest.newBuilder(uri).header("Origin", "app://youfy")
                    .header("Access-Control-Request-Method", "GET")
                    .header("Access-Control-Request-Headers", "x-youfy-session")
                    .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
                assertEquals(204, client.send(preflight, HttpResponse.BodyHandlers.discarding()).statusCode());
                var missing = send(client, uri.resolve("/api/v1/missing"), credentials.control(), null);
                assertEquals(404, missing.statusCode());
                assertTrue(missing.headers().firstValue("Content-Type").orElseThrow().startsWith("application/problem+json"));
            }
        }
    }

    private HttpResponse<String> send(HttpClient client, URI uri, String token, String origin) throws Exception {
        var request = HttpRequest.newBuilder(uri).header("X-YouFy-Session", token);
        if (origin != null) request.header("Origin", origin);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
