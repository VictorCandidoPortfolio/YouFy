package io.youfy.queue;

import io.youfy.YouFyApplication;
import io.youfy.foundation.LoopbackCredentials;
import io.youfy.importing.AudioSource;
import io.youfy.storage.Publications;
import io.youfy.conversion.IndividualConversion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QueueIntegrationTest {
    @TempDir Path root;
    private static final UUID VALID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID KEY = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Configuration(proxyBeanMethods = false)
    @Profile("queue-fixture")
    static class Fixture {
        @Bean @Primary AudioSource testSource() {
            var mock = mock(AudioSource.class);
            when(mock.find(VALID)).thenReturn(Optional.of(new AudioSource.Item("abcdefghijk", 40_000L, 128.0)));
            return mock;
        }
        @Bean @Primary QueueWork testWork() {
            return new QueueWork(null, null) {
                @Override void verifyDestination(Publications publications, tools.jackson.databind.JsonNode configuration) { }
                @Override IndividualConversion.Output perform(QueueRepository.Attempt attempt, BooleanSupplier cancelled, IntConsumer progress) throws Exception {
                    progress.accept(40);
                    if (attempt.options().quality() == 128 && attempt.task().retryOfTaskId() == null) throw new java.io.IOException();
                    if (attempt.options().quality() == 320) {
                        while (!cancelled.getAsBoolean()) Thread.sleep(10);
                    }
                    return null;
                }
            };
        }
    }

    @Test void authenticatesRestAndSseAndKeepsBatchSubmissionIdempotent() throws Exception {
        var credentials = new LoopbackCredentials("b".repeat(64), "a".repeat(64));
        try (var context = (ServletWebServerApplicationContext) new SpringApplicationBuilder(YouFyApplication.class, Fixture.class)
            .profiles("queue-fixture").initializers(ctx -> ctx.getBeanFactory().registerSingleton("loopbackCredentials", credentials))
            .run("--youfy.data-dir=" + root); var client = HttpClient.newHttpClient()) {
            String base = "http://127.0.0.1:" + context.getWebServer().getPort() + "/api/v1";
            var grant = context.getBean(Publications.class).choose(root);
            assertEquals("selected", grant.status(), grant.toString());
            var json = JsonMapper.builder().build();
            var request = request(base + "/events", credentials.session()).header("Accept", "text/event-stream").build();
            var eventResponse = client.send(request, HttpResponse.BodyHandlers.ofLines());
            assertEquals(200, eventResponse.statusCode());
            try (var stream = eventResponse.body()) {
                var lines = stream.iterator();
                var readyFrame = frame(lines);
                assertEquals("ready", readyFrame.get("event"));
                var ready = json.readTree(readyFrame.get("data"));
                String batch = """
                    {"items":[
                    {"importItemId":"%s","quality":128,"metadata":{},"organizeByArtistAlbum":false,"qualityWarningAcknowledged":true,"destinationGrantId":"%s"},
                    {"importItemId":"11111111-1111-1111-1111-111111111111","quality":128,"metadata":{},"organizeByArtistAlbum":false}]}
                    """.formatted(VALID, grant.grantId());
                var response = submit(client, base, credentials.session(), batch);
                assertEquals(202, response.statusCode(), response.body());
                assertEquals(response.body(), submit(client, base, credentials.session(), batch).body());
                assertEquals(409, submit(client, base, credentials.session(), batch.replace("128", "192")).statusCode());
                var result = json.readTree(response.body());
                assertEquals("IMPORT_ITEM_UNAVAILABLE", result.path("rejected").path(0).path("errors").path(0).asString());
                UUID id = UUID.fromString(result.path("accepted").path(0).path("id").asString());
                var created = frame(lines);
                assertEquals(ready.path("generation").asString() + ":1", created.get("id"));
                assertEquals("task.created", created.get("event"));
                var queue = context.getBean(ConversionQueue.class);
                await(queue, id, QueueRepository.State.FAILED);
                var failed = queue.snapshot();
                assertEquals(ready.path("generation").asString(), failed.generation().toString());
                assertTrue(failed.sequence() > 1);
                var retry = client.send(request(base + "/tasks/" + id + "/retry", credentials.session())
                    .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
                assertEquals(202, retry.statusCode(), retry.body());
                var retryId = UUID.fromString(json.readTree(retry.body()).path("id").asString());
                await(queue, retryId, QueueRepository.State.COMPLETED);
                var lateCancel = client.send(request(base + "/tasks/" + retryId + "/cancel", credentials.session())
                    .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
                assertEquals(409, lateCancel.statusCode(), lateCancel.body());
                var blocked = json.readTree(batch.replace("128", "320"));
                var pending = queue.enqueue(UUID.randomUUID(), blocked, List.of(VALID,
                    UUID.fromString("11111111-1111-1111-1111-111111111111"))).accepted().getFirst();
                await(queue, pending.id(), QueueRepository.State.PROCESSING);
                queue.cancel(pending.id());
                await(queue, pending.id(), QueueRepository.State.CANCELLED);
                var snapshotResponse = client.send(request(base + "/tasks", credentials.session()).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
                assertEquals(200, snapshotResponse.statusCode(), snapshotResponse.body());
                var snapshot = json.readTree(snapshotResponse.body());
                assertEquals(3, snapshot.path("tasks").size());
                assertEquals(queue.snapshot().sequence(), snapshot.path("sequence").asLong());
                try (var resumed = client.send(request, HttpResponse.BodyHandlers.ofLines()).body()) {
                    var announcement = json.readTree(frame(resumed.iterator()).get("data"));
                    assertEquals(queue.snapshot().sequence(), announcement.path("sequence").asLong());
                    assertEquals(ready.path("generation").asString(), announcement.path("generation").asString());
                }
            }
        }
    }

    private static Map<String, String> frame(Iterator<String> lines) {
        var frame = new HashMap<String, String>();
        while (lines.hasNext()) {
            String line = lines.next();
            if (line.isEmpty()) {
                if (!frame.isEmpty()) return frame;
            } else {
                int colon = line.indexOf(':');
                if (colon > 0) frame.put(line.substring(0, colon), line.substring(colon + 1).stripLeading());
            }
        }
        return frame;
    }

    private void await(ConversionQueue queue, UUID id, QueueRepository.State state) throws InterruptedException {
        for (int i = 0; i < 120; i++) {
            if (queue.snapshot().tasks().stream().anyMatch(task -> task.id().equals(id) && task.status() == state)) return;
            Thread.sleep(25);
        }
        fail("Expected " + state);
    }

    private HttpResponse<String> submit(HttpClient client, String base, String token, String batch) throws Exception {
        return client.send(request(base + "/tasks", token).header("Idempotency-Key", KEY.toString())
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(batch)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String url, String token) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofSeconds(15))
            .header("Origin", "app://youfy").header("X-YouFy-Session", token);
    }
}
