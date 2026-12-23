package io.youfy.importing;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Service
class ImportSessions implements AutoCloseable {
    private static final int MAX_ITEMS = 2000;
    private final ImportSource source;
    private final Map<UUID, Job> jobs = new LinkedHashMap<>();
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(
        2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8));

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Item(UUID id, String url, String videoId, String playlistId, String title, Long durationMs,
                String channel, boolean thumbnailAvailable, String issue, boolean previouslyConverted,
                Map<String, Object> suggestedMetadata, @JsonIgnore URI thumbnail, @JsonIgnore Double audioBitrate) {
        Item markPreviouslyConverted() {
            return new Item(id, url, videoId, playlistId, title, durationMs, channel, thumbnailAvailable, issue, true,
                suggestedMetadata, thumbnail, audioBitrate);
        }
    }
    record Snapshot(UUID id, String status, List<Item> items) {}
    private static final class Job {
        final Instant created = Instant.now();
        volatile Snapshot snapshot;
        Job(UUID id) { snapshot = new Snapshot(id, "pending", List.of()); }
    }

    ImportSessions(ImportSource source) { this.source = source; }

    synchronized Snapshot create(List<String> urls) {
        purge();
        if (jobs.size() >= 16) throw new RejectedExecutionException();
        var job = new Job(UUID.randomUUID());
        var pending = job.snapshot;
        jobs.put(pending.id(), job);
        try { worker.execute(() -> run(job, urls)); }
        catch (RejectedExecutionException e) { jobs.remove(pending.id()); throw e; }
        return pending;
    }

    synchronized Snapshot find(UUID id) {
        purge();
        var job = jobs.get(id);
        return job == null ? null : job.snapshot;
    }

    synchronized URI image(UUID id) {
        purge();
        return jobs.values().stream().flatMap(j -> j.snapshot.items().stream())
            .filter(item -> item.id().equals(id) && item.thumbnailAvailable()).findFirst()
            .map(Item::thumbnail).orElse(null);
    }

    synchronized Optional<AudioSource.Item> audioItem(UUID id) {
        purge();
        return jobs.values().stream().flatMap(job -> job.snapshot.items().stream())
            .filter(item -> item.id().equals(id) && item.issue() == null)
            .findFirst().map(item -> new AudioSource.Item(item.videoId(), item.durationMs(), item.audioBitrate(), item.title()));
    }

    private void purge() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(30));
        jobs.values().removeIf(job -> job.created.isBefore(cutoff));
    }

    private void run(Job job, List<String> urls) {
        UUID id = job.snapshot.id();
        job.snapshot = new Snapshot(id, "processing", List.of());
        var items = new ArrayList<Item>();
        var seen = new HashSet<String>();
        for (String input : urls) {
            if (Thread.currentThread().isInterrupted()) return;
            if (items.size() >= MAX_ITEMS) { items.add(issue("", null, "IMPORT_LIMIT")); break; }
            YouTubeLink link;
            try { link = YouTubeLink.parse(input); }
            catch (IllegalArgumentException e) {
                items.add(issue(input, null, "UNSUPPORTED_SOURCE".equals(e.getMessage()) ? "UNSUPPORTED_SOURCE" : "INVALID_URL"));
                continue;
            }
            try {
                var batch = source.inspect(link);
                String playlistId = link.playlist() ? link.id() : null;
                int count = 0;
                for (var video : batch.videos()) {
                    if (count++ == 500 || items.size() >= MAX_ITEMS) break;
                    if (!YouTubeLink.videoId(video.id())) {
                        items.add(issue(link.url(), playlistId, "UNAVAILABLE"));
                        continue;
                    }
                    var canonical = new YouTubeLink(video.id(), false);
                    String problem = seen.add(video.id()) ? null : "DUPLICATE";
                    items.add(new Item(UUID.randomUUID(), canonical.url(), video.id(), playlistId, video.title(),
                        video.durationMs(), video.channel(), problem == null && video.thumbnail() != null, problem,
                        false, video.metadata(), video.thumbnail(), video.audioBitrate()));
                }
                if (batch.limited() || count > 500 || items.size() >= MAX_ITEMS) items.add(issue(link.url(), playlistId, "IMPORT_LIMIT"));
                else if (batch.partial()) items.add(issue(link.url(), playlistId, "PLAYLIST_PARTIAL"));
                else if (batch.videos().isEmpty()) items.add(issue(link.url(), playlistId, link.playlist() ? "PLAYLIST_EMPTY" : "UNAVAILABLE"));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                items.add(issue(link.url(), link.playlist() ? link.id() : null, "UNAVAILABLE"));
            }
            job.snapshot = new Snapshot(id, "processing", List.copyOf(items));
        }
        job.snapshot = new Snapshot(id, "completed", List.copyOf(items));
    }

    private static Item issue(String url, String playlist, String issue) {
        return new Item(UUID.randomUUID(), url, null, playlist, null, null, null, false, issue, false, null, null, null);
    }

    @Override @PreDestroy public void close() { worker.shutdownNow(); }
}
