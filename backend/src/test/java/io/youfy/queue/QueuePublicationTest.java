package io.youfy.queue;

import io.youfy.YouFyApplication;
import io.youfy.conversion.ConversionOptions;
import io.youfy.foundation.DatabaseWrites;
import io.youfy.foundation.LoopbackCredentials;
import io.youfy.importing.AudioSource;
import io.youfy.storage.Publications;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import static org.junit.jupiter.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
class QueuePublicationTest {
    @TempDir Path root;
    private final LoopbackCredentials credentials = new LoopbackCredentials("b".repeat(64), "a".repeat(64));
    private final JsonMapper json = JsonMapper.builder().build();

    @Test void reconcilesReservedPublicationsAndExportsOnlyTheProvenFile() throws Exception {
        var output = Files.createDirectory(root.resolve("output"));
        var media = Files.write(root.resolve("sample"), new byte[]{1, 2, 3, 4});
        UUID published;
        UUID lost;
        UUID cancelled;
        try (var context = start()) {
            var queue = context.getBean(ConversionQueue.class);
            var storage = context.getBean(Publications.class);
            var writes = context.getBean(DatabaseWrites.class);
            var repository = context.getBean(QueueRepository.class);
            var grant = storage.choose(output);
            assertEquals("selected", grant.status());

            var first = prepare(storage, writes, repository, grant.grantId(), "published", media);
            published = first.taskId();
            assertTrue(writes.inTransaction(() -> storage.reserve(first)));
            assertFalse(queue.cancel(published).cancelRequested());
            storage.publish(first);

            var second = prepare(storage, writes, repository, grant.grantId(), "foreign", media);
            lost = second.taskId();
            assertTrue(writes.inTransaction(() -> storage.reserve(second)));
            Files.write(output.resolve("foreign.mp3"), Files.readAllBytes(media));
            var third = prepare(storage, writes, repository, grant.grantId(), "cancelled", media);
            cancelled = third.taskId();
            assertTrue(queue.cancel(cancelled).cancelRequested());
            assertFalse(writes.inTransaction(() -> storage.reserve(third)));
            storage.cleanup(third);
        }
        try (var context = start(); var client = HttpClient.newHttpClient()) {
            var repository = context.getBean(QueueRepository.class);
            var completed = repository.get(published).task();
            assertEquals(QueueRepository.State.COMPLETED, completed.status());
            assertNotNull(completed.fileId());
            assertEquals(QueueRepository.State.FAILED, repository.get(lost).task().status());
            assertEquals(QueueRepository.State.CANCELLED, repository.get(cancelled).task().status());
            assertFalse(Files.exists(output.resolve("cancelled.mp3")));
            assertArrayEquals(Files.readAllBytes(media), Files.readAllBytes(output.resolve("foreign.mp3")));
            try (var paths = Files.list(output)) { assertEquals(2, paths.count()); }

            String base = "http://127.0.0.1:" + context.getWebServer().getPort() + "/api/v1";
            var history = client.send(request(base + "/history?status=COMPLETED&q=abcdefghijk&size=1").GET().build(),
                HttpResponse.BodyHandlers.ofString());
            assertEquals(200, history.statusCode(), history.body());
            var historyPage = json.readTree(history.body());
            assertEquals(1, historyPage.path("total").asInt());
            var entry = historyPage.path("items").get(0);
            assertTrue(entry.path("fileAvailable").asBoolean());
            assertEquals(output.resolve("published.mp3").toString(), entry.path("filePath").asString());
            assertFalse(entry.path("configuration").has("storageIdentity"));
            assertEquals(128, entry.path("configuration").path("quality").asInt());
            var later = client.send(request(base + "/history?from=2099-01-01T00%3A00%3A00Z").GET().build(),
                HttpResponse.BodyHandlers.ofString());
            assertEquals(0, json.readTree(later.body()).path("total").asInt());
            var secondPage = client.send(request(base + "/history?size=1&page=1").GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(3, json.readTree(secondPage.body()).path("total").asInt());
            assertEquals(1, json.readTree(secondPage.body()).path("items").size());
            var download = client.send(request(base + "/files/" + completed.fileId() + "/download").GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, download.statusCode());
            assertEquals("audio/mpeg", download.headers().firstValue("Content-Type").orElseThrow());
            assertArrayEquals(Files.readAllBytes(media), download.body());
            Files.move(output.resolve("published.mp3"), output.resolve("moved.mp3"));
            var moved = client.send(request(base + "/history?status=COMPLETED").GET().build(), HttpResponse.BodyHandlers.ofString());
            var movedEntry = json.readTree(moved.body()).path("items").get(0);
            assertFalse(movedEntry.path("fileAvailable").asBoolean());
            assertEquals(output.resolve("published.mp3").toString(), movedEntry.path("filePath").asString());
            Files.move(output.resolve("moved.mp3"), output.resolve("published.mp3"));
            var deletion = client.send(request(base + "/history/" + entry.path("id").asString()).DELETE().build(),
                HttpResponse.BodyHandlers.discarding());
            assertEquals(204, deletion.statusCode());
            var hidden = client.send(request(base + "/history?status=COMPLETED").GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(0, json.readTree(hidden.body()).path("total").asInt());
            assertArrayEquals(download.body(), Files.readAllBytes(output.resolve("published.mp3")));
            assertEquals(QueueRepository.State.COMPLETED, repository.get(published).task().status());
            var zip = zip(client, base, completed.fileId());
            assertEquals(200, zip.statusCode());
            try (var contents = new ZipInputStream(new ByteArrayInputStream(zip.body()))) {
                assertEquals("published.mp3", contents.getNextEntry().getName());
                assertArrayEquals(download.body(), contents.readAllBytes());
                assertNull(contents.getNextEntry());
            }
            UUID missing = UUID.randomUUID();
            var incomplete = zip(client, base, completed.fileId(), missing);
            assertEquals(404, incomplete.statusCode());
            assertEquals(missing.toString(), json.readTree(incomplete.body()).path("missingFileIds").path(0).asString());
            Files.delete(output.resolve("published.mp3"));
            Files.write(output.resolve("published.mp3"), download.body());
            assertEquals(404, zip(client, base, completed.fileId()).statusCode());
        }
    }

    private Publications.Prepared prepare(Publications storage, DatabaseWrites writes, QueueRepository repository,
                                          UUID grant, String name, Path media) throws Exception {
        var configuration = json.readTree("""
            {"destinationGrantId":"%s","fileName":"%s","metadata":{},"organizeByArtistAlbum":false}
            """.formatted(grant, name));
        var source = new AudioSource.Item("abcdefghijk", 40000L, 128.0);
        var snapshot = storage.configuration(configuration, name, source.videoId(), null);
        UUID id = writes.inTransaction(() -> {
            var created = repository.create(source, new ConversionOptions(128, null, null, 40000L), snapshot.toString(), null);
            assertEquals(created.task().id(), repository.claim().task().id());
            return created.task().id();
        });
        return storage.prepare(id, snapshot, media, () -> false);
    }

    private HttpResponse<byte[]> zip(HttpClient client, String base, UUID... ids) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("fileIds", ids));
        return client.send(request(base + "/exports/zip").header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("X-YouFy-Session", credentials.control()).timeout(Duration.ofSeconds(10));
    }

    private ServletWebServerApplicationContext start() {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(YouFyApplication.class)
            .initializers(ctx -> ctx.getBeanFactory().registerSingleton("loopbackCredentials", credentials))
            .run("--youfy.data-dir=" + root.resolve("data"));
    }
}
