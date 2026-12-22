package io.youfy.conversion;

import io.youfy.foundation.ProcessRunner;
import java.io.IOException;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.function.IntConsumer;

final class Mp3Encoder {
    private final Path tools;

    Mp3Encoder(Path tools) { this.tools = tools; }

    static Path toolsDirectory(Path media) throws IOException {
        try (var files = Files.find(media.resolve("ffmpeg"), 4,
                (path, attributes) -> attributes.isRegularFile() && path.getFileName().toString().equals("ffmpeg.exe"))) {
            var candidates = files.limit(2).toList();
            if (candidates.size() != 1 || !Files.isRegularFile(candidates.getFirst().resolveSibling("ffprobe.exe"))) {
                throw new IOException("Ferramentas FFmpeg indisponíveis.");
            }
            return candidates.getFirst().getParent();
        }
    }

    double encode(Path source, Path output, ConversionOptions options, IntConsumer progress)
        throws IOException, InterruptedException {
        return encode(source, output, options, progress, () -> false);
    }

    double encode(Path source, Path output, ConversionOptions options, IntConsumer progress,
                  java.util.function.BooleanSupplier cancelled) throws IOException, InterruptedException {
        Path directory = output.toAbsolutePath().getParent();
        if (!Files.isRegularFile(source) || !source.toAbsolutePath().getParent().equals(directory)
            || Files.exists(output, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Entrada ou saída inválida.");
        var runner = new ProcessRunner(Map.of("ffmpeg", tools.resolve("ffmpeg.exe"),
            "ffprobe", tools.resolve("ffprobe.exe")), directory);
        var args = new ArrayList<>(List.of("-nostdin", "-v", "error", "-n", "-protocol_whitelist", "file",
            "-i", source.toAbsolutePath().toString()));
        if (options.startMs() != null) {
            args.addAll(List.of("-ss", seconds(options.startMs()), "-t", seconds(options.endMs() - options.startMs())));
        }
        args.addAll(List.of("-map", "0:a:0", "-map_metadata", "-1", "-vn", "-c:a", "libmp3lame",
            "-b:a", options.quality() + "k", "-f", "mp3", output.toAbsolutePath().toString()));
        progress.accept(0);
        requireSuccess(runner.run("ffmpeg", args, Duration.ofMinutes(30), cancelled), "ENCODING_FAILED");
        var probe = runner.run("ffprobe", List.of("-v", "error", "-protocol_whitelist", "file", "-select_streams",
            "a:0", "-show_entries", "stream=codec_name:format=duration", "-of", "json",
            output.toAbsolutePath().toString()), Duration.ofSeconds(20), cancelled);
        requireSuccess(probe, "AUDIO_VERIFICATION_FAILED");
        var result = probe.jsonOutput();
        double duration = result.path("format").path("duration").asDouble(-1);
        if (!"mp3".equals(result.path("streams").path(0).path("codec_name").asString())
            || !Double.isFinite(duration) || duration <= 0
            || (options.startMs() != null && Math.abs(duration - (options.endMs() - options.startMs()) / 1000.0) > 0.5)) {
            throw new IOException("AUDIO_VERIFICATION_FAILED");
        }
        progress.accept(100);
        return duration;
    }

    private static String seconds(long millis) { return java.math.BigDecimal.valueOf(millis, 3).toPlainString(); }

    private static void requireSuccess(ProcessRunner.Result result, String code) throws IOException {
        if (result.outcome() != ProcessRunner.Outcome.EXITED || !Integer.valueOf(0).equals(result.exitCode())) {
            throw new IOException(result.outcome() == ProcessRunner.Outcome.TIMED_OUT ? "CONVERSION_TIMEOUT" : code);
        }
    }
}
