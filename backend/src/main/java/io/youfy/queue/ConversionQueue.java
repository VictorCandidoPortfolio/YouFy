package io.youfy.queue;

import io.youfy.conversion.ConversionPreviewController;
import io.youfy.foundation.DatabaseWrites;
import io.youfy.importing.AudioSource;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.event.EventListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@DependsOnDatabaseInitialization
class ConversionQueue {
    private static final int CONCURRENCY = 2;
    private static final int MAX_ACTIVE = 1000;
    record Snapshot(UUID generation, long sequence, List<QueueRepository.Task> tasks) {}
    record Rejection(UUID importItemId, List<String> errors, List<String> warnings) {}
    record BatchResult(List<QueueRepository.Task> accepted, List<Rejection> rejected) {}
    private record Submission(JsonNode fingerprint, BatchResult result) {}

    static class Conflict extends RuntimeException {}
    static class Missing extends RuntimeException {}

    private final QueueRepository repository;
    private final DatabaseWrites writes;
    private final AudioSource sources;
    private final QueueWork work;
    private final QueueEvents events = new QueueEvents();
    private final UUID generation = UUID.randomUUID();
    private final ExecutorService workers = Executors.newFixedThreadPool(CONCURRENCY);
    private final Map<UUID, AtomicBoolean> running = new HashMap<>();
    private final Map<UUID, Submission> submissions = new HashMap<>();
    private long sequence;
    private boolean closing;

    ConversionQueue(QueueRepository repository, DatabaseWrites writes, AudioSource sources, QueueWork work) {
        this.repository = repository;
        this.writes = writes;
        this.sources = sources;
        this.work = work;
    }

    @EventListener(ApplicationReadyEvent.class)
    synchronized void start() {
        writes.inTransaction(() -> { repository.recover(); return null; });
        dispatch();
    }

    synchronized Snapshot snapshot() { return new Snapshot(generation, sequence, repository.snapshot()); }
    synchronized SseEmitter subscribe() { return events.subscribe(generation, sequence); }

    synchronized BatchResult enqueue(UUID key, JsonNode batch, List<UUID> ids) {
        var previous = submissions.get(key);
        if (previous != null) {
            if (!previous.fingerprint().equals(batch)) throw new Conflict();
            return previous.result();
        }
        if (closing || submissions.size() >= 512) throw new RejectedExecutionException();
        var accepted = new ArrayList<QueueRepository.Task>();
        var rejected = new ArrayList<Rejection>();
        var seen = new HashSet<UUID>();
        writes.inTransaction(() -> {
            int remaining = MAX_ACTIVE - repository.activeCount();
            for (int index = 0; index < ids.size(); index++) {
                UUID id = ids.get(index);
                if (!seen.add(id)) { rejected.add(reject(id, "DUPLICATE_ITEM")); continue; }
                if (remaining <= 0) { rejected.add(reject(id, "QUEUE_LIMIT")); continue; }
                var source = sources.find(id);
                if (source.isEmpty()) { rejected.add(reject(id, "IMPORT_ITEM_UNAVAILABLE")); continue; }
                var payload = batch.path("items").get(index);
                try {
                    var options = ConversionPreviewController.options(payload, source.get());
                    if (!payload.path("qualityWarningAcknowledged").asBoolean(false)) {
                        rejected.add(new Rejection(id, List.of("QUALITY_CONFIRMATION_REQUIRED"),
                            List.of(options.warning(source.get().audioBitrate()))));
                        continue;
                    }
                    accepted.add(repository.create(source.get(), options, payload.toString(), null).task());
                    remaining--;
                } catch (IllegalArgumentException e) { rejected.add(reject(id, e.getMessage())); }
            }
            return null;
        });
        var response = new BatchResult(List.copyOf(accepted), List.copyOf(rejected));
        submissions.put(key, new Submission(batch, response));
        accepted.forEach(task -> emit("task.created", task));
        dispatch();
        return response;
    }

    synchronized QueueRepository.Task cancel(UUID id) {
        var attempt = require(id);
        var state = attempt.task().status();
        if (state == QueueRepository.State.CANCELLED || attempt.task().cancelRequested()) return attempt.task();
        if (state != QueueRepository.State.PENDING && state != QueueRepository.State.PROCESSING) throw new Conflict();
        var task = writes.inTransaction(() -> repository.cancel(attempt));
        var control = running.get(id);
        if (control != null) control.set(true);
        emit(task.status() == QueueRepository.State.CANCELLED ? "task.cancelled" : "task.state", task);
        return task;
    }

    synchronized QueueRepository.Task retry(UUID id) {
        var previous = require(id);
        if (closing || previous.task().status() != QueueRepository.State.FAILED || repository.retried(id)
            || repository.activeCount() >= MAX_ACTIVE) throw new Conflict();
        var task = writes.inTransaction(() ->
            repository.create(previous.source(), previous.options(), previous.configuration(), id).task());
        emit("task.created", task);
        dispatch();
        return task;
    }

    private QueueRepository.Attempt require(UUID id) {
        var attempt = repository.get(id);
        if (attempt == null) throw new Missing();
        return attempt;
    }

    private void dispatch() {
        while (!closing && running.size() < CONCURRENCY) {
            var next = writes.inTransaction(repository::claim);
            if (next == null) return;
            var id = next.task().id();
            var cancelled = new AtomicBoolean();
            running.put(id, cancelled);
            emit("task.state", next.task());
            workers.execute(() -> execute(next, cancelled));
        }
    }

    private void execute(QueueRepository.Attempt attempt, AtomicBoolean cancelled) {
        UUID id = attempt.task().id();
        long[] last = { 0 };
        String failure = "CONVERSION_FAILED";
        try {
            if (!cancelled.get()) work.perform(attempt, cancelled::get, value -> {
                long now = System.nanoTime();
                if (last[0] == 0 || now - last[0] >= 500_000_000L) {
                    last[0] = now;
                    progress(id, Math.min(99, Math.max(0, value)));
                }
            });
            failure = null;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            complete(id, cancelled.get(), failure);
        }
    }

    private synchronized void progress(UUID id, int value) {
        var task = writes.inTransaction(() -> repository.progress(id, value));
        if (task != null) emit("task.progress", task);
    }

    private synchronized void complete(UUID id, boolean cancelled, String failure) {
        try {
            var current = require(id);
            var state = cancelled || current.task().cancelRequested() ? QueueRepository.State.CANCELLED
                : failure == null ? QueueRepository.State.COMPLETED : QueueRepository.State.FAILED;
            var task = writes.inTransaction(() -> repository.finish(current, state,
                state == QueueRepository.State.FAILED ? failure : null));
            emit(switch (state) {
                case CANCELLED -> "task.cancelled";
                case COMPLETED -> "task.completed";
                default -> "task.failed";
            }, task);
        } finally {
            running.remove(id);
            dispatch();
        }
    }

    private void emit(String event, QueueRepository.Task task) {
        events.publish(event, new QueueEvents.Event(generation, ++sequence, task));
    }

    private static Rejection reject(UUID id, String code) { return new Rejection(id, List.of(code), List.of()); }

    @EventListener(ContextClosedEvent.class)
    @PreDestroy void close() {
        synchronized (this) {
            if (closing) return;
            closing = true;
            for (var id : List.copyOf(running.keySet())) cancel(id);
            workers.shutdown();
        }
        events.close();
        try {
            if (!workers.awaitTermination(5, TimeUnit.SECONDS)) workers.shutdownNow();
        } catch (InterruptedException e) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
