package io.youfy.importing;

import io.youfy.YouFyApplication;
import io.youfy.foundation.LoopbackCredentials;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;
import java.net.*;
import java.net.http.*;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ImportHttpTest {
    @TempDir Path root;
    @Configuration(proxyBeanMethods = false)
    @org.springframework.context.annotation.Profile("import-fixture")
    static class Fixture {
        @Bean @Primary ImportSource fixtureSource() {
            return new ImportSource() {
                public Batch inspect(YouTubeLink link) {
                    return new Batch(List.of(new Video(link.id(), "Fixture", null, 1000L,
                        URI.create("https://i.ytimg.com/fixture.jpg"), java.util.Map.of("title", "Fixture"), null)), false, false);
                }
                public Thumbnail thumbnail(URI uri) throws Exception {
                    var bytes = new java.io.ByteArrayOutputStream();
                    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 6, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
                    return new Thumbnail(bytes.toByteArray(), "image/png");
                }
            };
        }
    }

    @Test void createsSessionAndServesLocalThumbnailWithAuthentication() throws Exception {
        String renderer = "a".repeat(64);
        var credentials = new LoopbackCredentials("b".repeat(64), renderer);
        try (var context = (ServletWebServerApplicationContext) new SpringApplicationBuilder(YouFyApplication.class, Fixture.class)
             .profiles("import-fixture")
             .initializers(ctx -> ctx.getBeanFactory().registerSingleton("loopbackCredentials", credentials))
             .run("--youfy.data-dir=" + root); var client = HttpClient.newHttpClient()) {
            var previous = java.util.UUID.randomUUID();
            context.getBean(org.springframework.jdbc.core.JdbcTemplate.class).update("""
                INSERT INTO conversion_attempt(id,video_id,source_url,quality,configuration,status,progress,version,created_at)
                VALUES(?,'abcdefghijk','https://www.youtube.com/watch?v=abcdefghijk',128,'{}','COMPLETED',100,1,'2025-01-01T00:00:00Z')
                """, previous.toString());
            String base = "http://127.0.0.1:" + context.getWebServer().getPort() + "/api/v1/imports";
            var json = JsonMapper.builder().build();
            var cors = HttpRequest.newBuilder(URI.create(base)).header("Origin", "app://youfy")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,x-youfy-session")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
            assertEquals(204, client.send(cors, HttpResponse.BodyHandlers.discarding()).statusCode());
            assertEquals(400, post(client, base, renderer, "{\"urls\":[]}").statusCode());
            var posted = post(client, base, renderer, "{\"urls\":[\"https://youtu.be/abcdefghijk\"]}");
            assertEquals(202, posted.statusCode(), posted.body());
            String session = base + "/" + json.readTree(posted.body()).path("id").asString();
            String item = null;
            for (int i = 0; i < 100; i++) {
                var result = client.send(auth(session, renderer).GET().build(), HttpResponse.BodyHandlers.ofString());
                var view = json.readTree(result.body());
                if ("completed".equals(view.path("status").asString())) {
                    var entry = view.path("items").get(0);
                    assertEquals("Fixture", entry.path("title").asString());
                    assertFalse(entry.has("thumbnail"));
                    assertEquals("Fixture", entry.path("suggestedMetadata").path("title").asString());
                    assertFalse(entry.path("suggestedMetadata").has("artist"));
                    assertTrue(entry.path("previouslyConverted").asBoolean());
                    item = entry.path("id").asString();
                    break;
                }
                Thread.sleep(20);
            }
            assertNotNull(item);
            String history = base.replace("/imports", "/history") + "/" + previous;
            var deletePreflight = auth(history, renderer).header("Access-Control-Request-Method", "DELETE")
                .header("Access-Control-Request-Headers", "x-youfy-session")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
            assertEquals(204, client.send(deletePreflight, HttpResponse.BodyHandlers.discarding()).statusCode());
            assertEquals(204, client.send(auth(history, renderer).DELETE().build(), HttpResponse.BodyHandlers.discarding()).statusCode());
            var refreshed = client.send(auth(session, renderer).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertFalse(json.readTree(refreshed.body()).path("items").get(0).path("previouslyConverted").asBoolean());
            String image = base + "/items/" + item + "/thumbnail";
            var response = client.send(auth(image, renderer).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, response.statusCode());
            assertEquals("image/png", response.headers().firstValue("Content-Type").orElseThrow());
            assertEquals(403, client.send(HttpRequest.newBuilder(URI.create(image)).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode());
            String coverUrl = base.replace("/imports", "/covers");
            var invalidCover = client.send(auth(coverUrl, renderer).header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(new byte[]{1, 2})).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(400, invalidCover.statusCode());
            assertEquals("INVALID_COVER_IMAGE", json.readTree(invalidCover.body()).path("code").asString());
            var local = client.send(auth(coverUrl, renderer).header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(response.body())).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(201, local.statusCode(), local.body());
            var original = client.send(auth(coverUrl + "?importItemId=" + item, renderer)
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(201, original.statusCode(), original.body());
            var originalId = json.readTree(original.body()).path("id").asString();
            String previewUrl = base.replace("/imports", "/tasks/preview");
            var batch = """
                {"items":[
                  {"importItemId":"%s","quality":192,"startMs":0,"endMs":500,"metadata":{},"organizeByArtistAlbum":false},
                  {"importItemId":"00000000-0000-0000-0000-000000000001","quality":128,"metadata":{},"organizeByArtistAlbum":false}
                ]}
                """.formatted(item);
            var preview = post(client, previewUrl, renderer, batch);
            assertEquals(200, preview.statusCode(), preview.body());
            var results = json.readTree(preview.body()).path("items");
            assertTrue(results.get(0).path("errors").isEmpty());
            var validCover = post(client, previewUrl, renderer, batch.replace("\"metadata\":{}",
                "\"metadata\":{},\"coverSource\":\"original\",\"coverId\":\"" + originalId + "\""));
            assertTrue(json.readTree(validCover.body()).path("items").get(0).path("errors").isEmpty());
            var mixedCover = post(client, previewUrl, renderer, batch.replace("\"metadata\":{}",
                "\"metadata\":{},\"coverSource\":\"local\",\"coverId\":\"" + originalId + "\""));
            assertEquals("COVER_UNAVAILABLE", json.readTree(mixedCover.body()).path("items").get(0).path("errors").get(0).asString());
            assertEquals("QUALITY_UNKNOWN", results.get(0).path("warnings").get(0).asString());
            assertEquals("IMPORT_ITEM_UNAVAILABLE", results.get(1).path("errors").get(0).asString());
            var invalid = post(client, previewUrl, renderer, batch.replace("500", "1500"));
            assertEquals("INVALID_RANGE", json.readTree(invalid.body()).path("items").get(0).path("errors").get(0).asString());
            assertEquals(400, post(client, base.replace("/imports", "/tasks"), renderer, "{}").statusCode(),
                "Submission requires an idempotency key");
        }
    }

    @Test void proxyDeniesUnapprovedConnectRequests() throws Exception {
        try (var proxy = new RestrictedProxy(); var client = new Socket()) {
            client.connect(proxy.address());
            client.setSoTimeout(2000);
            client.getOutputStream().write("CONNECT 127.0.0.1:443 HTTP/1.1\r\n\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            assertTrue(new String(client.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII)
                .startsWith("HTTP/1.1 403"));
        }
    }

    private HttpRequest.Builder auth(String url, String token) {
        return HttpRequest.newBuilder(URI.create(url)).header("Origin", "app://youfy").header("X-YouFy-Session", token);
    }

    private HttpResponse<String> post(HttpClient client, String url, String token, String body) throws Exception {
        return client.send(auth(url, token).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString());
    }
}
