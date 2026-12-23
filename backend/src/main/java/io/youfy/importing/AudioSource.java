package io.youfy.importing;

import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

@Service
public class AudioSource {
    public record Item(String videoId, Long durationMs, Double audioBitrate, String title) {
        public Item(String videoId, Long durationMs, Double audioBitrate) { this(videoId, durationMs, audioBitrate, null); }
    }
    private final ImportSessions sessions;
    private final YtDlpImportSource adapter;
    private final ImportSource imports;

    AudioSource(ImportSessions sessions, YtDlpImportSource adapter, ImportSource imports) {
        this.sessions = sessions;
        this.adapter = adapter;
        this.imports = imports;
    }

    public Optional<Item> find(UUID id) { return sessions.audioItem(id); }
    public byte[] originalImage(UUID id) throws Exception {
        var uri = sessions.image(id);
        if (uri == null) return null;
        var image = imports.thumbnail(uri);
        return image == null ? null : image.bytes();
    }
    public Path extract(Item item, Path workspace) throws IOException, InterruptedException {
        return extract(item, workspace, () -> false);
    }
    public Path extract(Item item, Path workspace, java.util.function.BooleanSupplier cancelled) throws IOException, InterruptedException {
        return adapter.extractAudio(item.videoId(), workspace, cancelled);
    }
}
