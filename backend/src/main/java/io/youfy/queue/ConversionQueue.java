package io.youfy.queue;

import io.youfy.conversion.ConversionPreviewController;
import io.youfy.foundation.DatabaseWrites;
import io.youfy.importing.AudioSource;
import io.youfy.metadata.AudioMetadata;
import io.youfy.metadata.Covers;
import io.youfy.settings.Settings;
import io.youfy.storage.Publications;
import io.youfy.storage.StoragePaths;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.event.EventListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@DependsOnDatabaseInitialization
class ConversionQueue {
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
    private final Publications publications;
    private final Covers covers;
    private final Settings settings;
    private final JsonMapper json = JsonMapper.builder().build();
    private final QueueEvents events = new QueueEvents();
    private final UUID generation = UUID.randomUUID();
    private final ExecutorService workers = Executors.newFixedThreadPool(Settings.MAX_CONCURRENT);
    private final Map<UUID, AtomicBoolean> running = new HashMap<>();
    private final Map<UUID, Submission> submissions = new HashMap<>();
    private long sequence;
    private boolean closing;

    ConversionQueue(QueueRepository repository, DatabaseWrites writes, AudioSource sources, QueueWork work, Publications publications,
                    Covers covers, Settings settings) {
        this.repository = repository;
        this.writes = writes;
        this.sources = sources;
        this.work = work;
        this.publications = publications;
        this.covers = covers;
        this.settings = settings;
    }

    @EventListener(ApplicationReadyEvent.class)
    synchronized void start() {
        publications.reapWorkspaces();
        for (var prepared : publications.pending()) {
            var attempt = require(prepared.taskId());
            if (attempt.task().status() == QueueRepository.State.PROCESSING && publications.published(prepared)) {
                writes.inTransaction(() -> repository.finish(attempt, QueueRepository.State.COMPLETED, null, publications.confirm(prepared)));
            }
            publications.cleanup(prepared);
        }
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
            var preferences = settings.current();
            int remaining = MAX_ACTIVE - repository.activeCount();
            for (int index = 0; index < ids.size(); index++) {
                UUID id = ids.get(index);
                if (!seen.add(id)) { rejected.add(reject(id, "DUPLICATE_ITEM")); continue; }
                if (remaining <= 0) { rejected.add(reject(id, "QUEUE_LIMIT")); continue; }
                var source = sources.find(id);
                if (source.isEmpty()) { rejected.add(reject(id, "IMPORT_ITEM_UNAVAILABLE")); continue; }
                var payload = batch.path("items").get(index);
                try {
                    var options = ConversionPreviewController.options(payload, source.get(), preferences.quality());
                    AudioMetadata.parse(payload.path("metadata"));
                    var cover = covers.validate(payload, id);
                    if (!payload.path("qualityWarningAcknowledged").asBoolean(false)) {
                        rejected.add(new Rejection(id, List.of("QUALITY_CONFIRMATION_REQUIRED"),
                            List.of(options.warning(source.get().audioBitrate()))));
                        continue;
                    }
                    var config = publications.configuration(payload, source.get().title(), source.get().videoId(), preferences.destination());
                    config.put("quality", options.quality());
                    config.remove("coverId");
                    if (cover != null) config.put("coverId", cover.toString());
                    var task = repository.create(source.get(), options, config.toString(), null).task();
                    covers.link(task.id(), cover);
                    accepted.add(task);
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
        if (publications.reserved(id)) return attempt.task();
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
        var task = writes.inTransaction(() -> {
            var created = repository.create(previous.source(), previous.options(), previous.configuration(), id).task();
            covers.copyLink(id, created.id());
            return created;
        });
        emit("task.created", task);
        dispatch();
        return task;
    }

    private QueueRepository.Attempt require(UUID id) {
        var attempt = repository.get(id);
        if (attempt == null) throw new Missing();
        return attempt;
    }

    @EventListener(Settings.Changed.class)
    synchronized void dispatch() {
        while (!closing) {
            var next = writes.inTransaction(() -> running.size() < settings.current().maxConcurrent() ? repository.claim() : null);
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
        Publications.Prepared prepared = null;
        boolean reserved = false;
        boolean published = false;
        try {
            if (cancelled.get()) return;
            var configuration = json.readTree(attempt.configuration());
            work.verifyDestination(publications, configuration);
            try (var artifact = work.perform(attempt, cancelled::get, value -> {
                long now = System.nanoTime();
                if (last[0] == 0 || now - last[0] >= 500_000_000L) {
                    last[0] = now;
                    progress(id, Math.min(99, Math.max(0, value)));
                }
            })) {
                if (artifact != null && !cancelled.get()) {
                    prepared = publications.prepare(id, configuration, artifact.file(), cancelled::get);
                }
            }
            if (prepared != null) {
                reserved = reserve(prepared);
                if (reserved) {
                    publications.publish(prepared);
                    published = true;
                }
            }
            failure = null;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            if (e instanceof StoragePaths.Failure storageFailure) failure = storageFailure.getMessage();
            if (e instanceof java.io.IOException && "COVER_UNAVAILABLE".equals(e.getMessage())) failure = e.getMessage();
            if (reserved && !published) published = publications.published(prepared);
        } finally {
            try {
                complete(id, cancelled.get(), failure, published ? prepared : null);
                if (prepared != null) publications.cleanup(prepared);
            } finally { release(id); }
        }
    }

    private synchronized boolean reserve(Publications.Prepared prepared) {
        return writes.inTransaction(() -> publications.reserve(prepared));
    }

    private synchronized void progress(UUID id, int value) {
        var task = writes.inTransaction(() -> repository.progress(id, value));
        if (task != null) emit("task.progress", task);
    }

    private synchronized void complete(UUID id, boolean cancelled, String failure, Publications.Prepared published) {
        var current = require(id);
        var state = published != null ? QueueRepository.State.COMPLETED
            : cancelled || current.task().cancelRequested() ? QueueRepository.State.CANCELLED
            : failure == null ? QueueRepository.State.COMPLETED : QueueRepository.State.FAILED;
        var task = writes.inTransaction(() -> repository.finish(current, state,
            state == QueueRepository.State.FAILED ? failure : null, published == null ? null : publications.confirm(published)));
        emit(switch (state) {
            case CANCELLED -> "task.cancelled";
            case COMPLETED -> "task.completed";
            default -> "task.failed";
        }, task);
    }

    private synchronized void release(UUID id) {
        running.remove(id);
        dispatch();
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
            for (var id : List.copyOf(running.keySet())) {
                if (require(id).task().status() == QueueRepository.State.PROCESSING) cancel(id);
            }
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
