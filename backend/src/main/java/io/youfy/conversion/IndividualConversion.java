package io.youfy.conversion;

import io.youfy.importing.AudioSource;
import io.youfy.storage.StoragePaths;
import io.youfy.storage.StorageBudget;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import java.util.function.IntConsumer;

@Service
public class IndividualConversion {
    private final AudioSource source;
    private final Path temporary;
    private final Path media;
    private final StorageBudget budget;
    private static final long MAX_AUDIO = 512L * 1024 * 1024;
    private static final long MAX_SOURCE = 1024L * 1024 * 1024;
    private static final long RESERVATION_STEP = 16L * 1024 * 1024;

    IndividualConversion(AudioSource source, @Value("${youfy.data-dir}") String data,
                         @Value("${YOUFY_MEDIA_DIR:.local/media}") String media, StorageBudget budget) {
        this.source = source;
        this.temporary = Path.of(data).resolve("tmp");
        this.media = Path.of(media).toAbsolutePath();
        this.budget = budget;
    }

    /** Runs one synchronous conversion. The caller owns the result until publication or close. */
    public Output convert(UUID itemId, ConversionOptions options, boolean acknowledged, IntConsumer progress)
        throws IOException, InterruptedException {
        var item = source.find(itemId).orElseThrow(() -> new IllegalArgumentException("IMPORT_ITEM_UNAVAILABLE"));
        return convert(item, options, acknowledged, progress, () -> false);
    }

    public Output convert(AudioSource.Item item, ConversionOptions options, boolean acknowledged, IntConsumer progress,
                          java.util.function.BooleanSupplier cancelled) throws IOException, InterruptedException {
        return convert(item, options, acknowledged, progress, cancelled, java.util.Map.of(), directory -> null);
    }

    @FunctionalInterface public interface CoverCopy { Path copy(Path directory) throws IOException; }

    public Output convert(AudioSource.Item item, ConversionOptions options, boolean acknowledged, IntConsumer progress,
                          java.util.function.BooleanSupplier cancelled, java.util.Map<String, String> tags, CoverCopy cover)
        throws IOException, InterruptedException {
        var validated = new ConversionOptions(options.quality(), options.startMs(), options.endMs(), item.durationMs());
        if (!acknowledged) throw new IllegalArgumentException(validated.warning(item.audioBitrate()));
        Path tools = Mp3Encoder.toolsDirectory(media);
        var lease = budget.reserve(temporary, RESERVATION_STEP);
        Output output = null;
        try {
            Path directory = StoragePaths.privateDirectory(temporary, "conversion-");
            output = new Output(directory, lease);
            Path picture = cover.copy(directory);
            progress.accept(0);
            var spaceExceeded = new java.util.concurrent.atomic.AtomicBoolean();
            Path candidate = output.file();
            java.util.function.BooleanSupplier stop = () -> {
                try {
                    long used = 0;
                    try (var files = Files.newDirectoryStream(directory)) {
                        for (Path file : files) {
                            try { used += Files.size(file); }
                            catch (NoSuchFileException ignored) { /* The extractor renamed a partial file. */ }
                        }
                    }
                    lease.grow((used / RESERVATION_STEP + 1) * RESERVATION_STEP);
                    boolean exceeded = (!Files.notExists(candidate) && Files.size(candidate) > MAX_AUDIO)
                        || Files.getFileStore(directory).getUsableSpace() < 512L * 1024 * 1024;
                    if (exceeded) spaceExceeded.set(true);
                } catch (NoSuchFileException ignored) { }
                catch (IOException error) { spaceExceeded.set(true); }
                return spaceExceeded.get() || cancelled.getAsBoolean();
            };
            Path audio;
            try { audio = source.extract(item, directory, stop); }
            catch (IOException error) {
                if (spaceExceeded.get()) throw new StoragePaths.Failure("INSUFFICIENT_STORAGE");
                throw error;
            }
            progress.accept(25);
            try {
                new Mp3Encoder(tools).encode(audio, candidate, validated, value -> {
                    if (value == 100) progress.accept(100);
                }, stop, tags, picture);
            } catch (IOException error) {
                if (spaceExceeded.get()) throw new StoragePaths.Failure("INSUFFICIENT_STORAGE");
                throw error;
            }
            if (Files.size(candidate) > MAX_AUDIO) throw new StoragePaths.Failure("INSUFFICIENT_STORAGE");
            lease.grow(Files.size(audio) + Files.size(candidate) + (picture == null ? 0 : Files.size(picture)));
            return output;
        } catch (IOException | InterruptedException | RuntimeException e) {
            try { if (output != null) output.close(); else lease.close(); }
            catch (IOException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
    }

    public static final class Output implements AutoCloseable {
        private final Path directory;
        private final StorageBudget.Lease lease;

        private Output(Path directory, StorageBudget.Lease lease) { this.directory = directory; this.lease = lease; }

        public Path file() { return directory.resolve("audio.mp3"); }
        @Override public void close() throws IOException {
            try {
                if (Files.notExists(directory, LinkOption.NOFOLLOW_LINKS)) return;
                try (var paths = Files.walk(directory)) {
                    for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                }
            } finally { lease.close(); }
        }
    }
}
