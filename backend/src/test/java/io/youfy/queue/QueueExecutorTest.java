package io.youfy.queue;

import io.youfy.YouFyApplication;
import io.youfy.conversion.ConversionOptions;
import io.youfy.foundation.DatabaseWrites;
import io.youfy.importing.AudioSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class QueueExecutorTest {
    @TempDir Path root;

    @Test void recoversInterruptedWorkLimitsClaimsAndPreservesPendingOnShutdown() throws Exception {
        try (var context = new SpringApplicationBuilder(YouFyApplication.class, QueueIntegrationTest.Fixture.class)
            .web(WebApplicationType.NONE).profiles("queue-fixture").run("--youfy.data-dir=" + root)) {
            var repository = context.getBean(QueueRepository.class);
            var writes = context.getBean(DatabaseWrites.class);
            var queue = context.getBean(ConversionQueue.class);
            var tasks = writes.inTransaction(() -> {
                var source = new AudioSource.Item("abcdefghijk", 40000L, 128.0);
                var options = new ConversionOptions(320, null, null, source.durationMs());
                var interrupted = repository.create(source, options, "{}", null).task();
                assertEquals(interrupted.id(), repository.claim().task().id());
                assertNull(repository.claim());
                return List.of(interrupted, repository.create(source, options, "{}", null).task(),
                    repository.create(source, options, "{}", null).task(), repository.create(source, options, "{}", null).task(),
                    repository.create(source, options, "{}", null).task());
            });
            queue.start();
            var snapshot = queue.snapshot().tasks();
            assertEquals("INTERRUPTED", snapshot.stream().filter(t -> t.id().equals(tasks.getFirst().id())).findFirst().orElseThrow().errorCode());
            assertEquals(2, snapshot.stream().filter(t -> t.status() == QueueRepository.State.PROCESSING).count());
            var pending = snapshot.stream().filter(t -> t.status() == QueueRepository.State.PENDING).toList();
            assertEquals(2, pending.size());
            assertEquals(QueueRepository.State.CANCELLED, queue.cancel(pending.getFirst().id()).status());
            queue.close();
            assertEquals(QueueRepository.State.PENDING, repository.get(pending.getLast().id()).task().status());
            assertEquals(3, queue.snapshot().tasks().stream().filter(t -> t.status() == QueueRepository.State.CANCELLED).count());
            assertEquals(0, queue.snapshot().tasks().stream().filter(t -> t.status() == QueueRepository.State.PROCESSING).count());
        }
    }
}
