package io.youfy.settings;

import io.youfy.YouFyApplication;
import io.youfy.foundation.LoopbackCredentials;
import io.youfy.storage.Publications;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class SettingsTest {
    @TempDir Path root;
    private final LoopbackCredentials credentials = new LoopbackCredentials("b".repeat(64), "a".repeat(64));
    private final JsonMapper json = JsonMapper.builder().build();

    @Test void persistsAllPreferencesAndRejectsInvalidChangesAtomically() throws Exception {
        Path destination = Files.createDirectory(root.resolve("output"));
        try (var client = HttpClient.newHttpClient()) {
            try (var context = start()) {
                var initial = json.readTree(call(client, context, "GET", null).body());
                assertEquals(192, initial.path("quality").asInt());
                assertEquals(2, initial.path("maxConcurrent").asInt());
                var grant = context.getBean(Publications.class).choose(destination);
                assertEquals("selected", grant.status());
                String body = """
                    {"quality":320,"maxConcurrent":4,"destinationGrantId":"%s"}
                    """.formatted(grant.grantId());
                assertEquals(200, call(client, context, "PUT", body).statusCode());
                for (String invalid : new String[]{"0", "-1", "2.5", "5"}) {
                    assertEquals(400, call(client, context, "PUT", "{\"quality\":128,\"maxConcurrent\":" + invalid + "}").statusCode());
                }
                assertEquals(400, call(client, context, "PUT",
                    "{\"quality\":128,\"maxConcurrent\":1,\"destinationGrantId\":\"00000000-0000-0000-0000-000000000000\"}").statusCode());
            }
            try (var context = start()) {
                var saved = json.readTree(call(client, context, "GET", null).body());
                assertEquals(320, saved.path("quality").asInt());
                assertEquals(4, saved.path("maxConcurrent").asInt());
                assertEquals(destination.toString(), saved.path("destinationDisplayPath").asString());
                assertFalse(saved.has("destinationIdentity"));
            }
        }
    }

    private HttpResponse<String> call(HttpClient client, ServletWebServerApplicationContext context, String method, String body)
        throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + context.getWebServer().getPort() + "/api/v1/settings"))
            .header("Origin", "app://youfy").header("X-YouFy-Session", credentials.session());
        if (body != null) request.header("Content-Type", "application/json");
        return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() :
            HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private ServletWebServerApplicationContext start() {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(YouFyApplication.class)
            .initializers(ctx -> ctx.getBeanFactory().registerSingleton("loopbackCredentials", credentials))
            .run("--youfy.data-dir=" + root.resolve("data"));
    }
}
