package io.youfy.conversion;

import io.youfy.importing.AudioSource;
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

    IndividualConversion(AudioSource source, @Value("${youfy.data-dir}") String data,
                         @Value("${YOUFY_MEDIA_DIR:.local/media}") String media) {
        this.source = source;
        this.temporary = Path.of(data).resolve("tmp");
        this.media = Path.of(media).toAbsolutePath();
    }

    /** Runs one synchronous conversion. The caller owns the result until publication or close. */
    public Output convert(UUID itemId, ConversionOptions options, boolean acknowledged, IntConsumer progress)
        throws IOException, InterruptedException {
        var item = source.find(itemId).orElseThrow(() -> new IllegalArgumentException("IMPORT_ITEM_UNAVAILABLE"));
        return convert(item, options, acknowledged, progress, () -> false);
    }

    public Output convert(AudioSource.Item item, ConversionOptions options, boolean acknowledged, IntConsumer progress,
                          java.util.function.BooleanSupplier cancelled) throws IOException, InterruptedException {
        var validated = new ConversionOptions(options.quality(), options.startMs(), options.endMs(), item.durationMs());
        if (!acknowledged) throw new IllegalArgumentException(validated.warning(item.audioBitrate()));
        Path tools = Mp3Encoder.toolsDirectory(media);
        if (Files.getFileStore(temporary).getUsableSpace() < 512L * 1024 * 1024) {
            throw new IOException("INSUFFICIENT_STORAGE");
        }
        Path directory = Files.createTempDirectory(temporary, "conversion-");
        var output = new Output(directory);
        try {
            progress.accept(0);
            Path audio = source.extract(item, directory, cancelled);
            progress.accept(25);
            new Mp3Encoder(tools).encode(audio, output.file(), validated, value -> {
                if (value == 100) progress.accept(100);
            }, cancelled);
            return output;
        } catch (IOException | InterruptedException | RuntimeException e) {
            try { output.close(); } catch (IOException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
    }

    public static final class Output implements AutoCloseable {
        private final Path directory;

        private Output(Path directory) { this.directory = directory; }

        public Path file() { return directory.resolve("audio.mp3"); }
        @Override public void close() throws IOException {
            if (Files.notExists(directory, LinkOption.NOFOLLOW_LINKS)) return;
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
