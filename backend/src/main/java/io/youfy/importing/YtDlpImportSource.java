package io.youfy.importing;

import io.youfy.foundation.ProcessRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import javax.imageio.ImageIO;
import java.io.*;
import java.net.*;
import java.nio.file.Path;
import java.nio.file.Files;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Semaphore;

@Component
class YtDlpImportSource implements ImportSource {
    private static final int MAX_IMAGE = 2 * 1024 * 1024;
    private final Path media;
    private final Path temporary;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Semaphore imageSlots = new Semaphore(2);

    YtDlpImportSource(@Value("${youfy.data-dir}") String data,
                     @Value("${YOUFY_MEDIA_DIR:.local/media}") String media) {
        this.media = Path.of(media).toAbsolutePath();
        temporary = Path.of(data).resolve("tmp");
    }

    @Override public Batch inspect(YouTubeLink link) throws Exception {
        try (var proxy = new RestrictedProxy()) {
            var runner = new ProcessRunner(Map.of("yt-dlp", media.resolve("yt-dlp.exe")), temporary, 2 * 1024 * 1024);
            var args = new ArrayList<>(List.of("--ignore-config", "--no-plugin-dirs", "--no-cache-dir",
                "--no-remote-components", "--no-js-runtimes", "--js-runtimes", "deno:" + media.resolve("deno/deno.exe"),
                "--skip-download", "--no-progress", "--no-warnings", "--encoding", "utf-8",
                "--socket-timeout", "12", "--retries", "1", "--extractor-retries", "1",
                "--use-extractors", "youtube,youtube:tab",
                "--proxy", "http://127.0.0.1:" + proxy.address().getPort(),
                "--print", "%(.{id,title,channel,uploader,duration,thumbnail,track,artist,album,genre,release_year,track_number,abr,availability})j"));
            if (link.playlist()) args.addAll(List.of("--flat-playlist", "--ignore-errors", "--playlist-end", "501"));
            else args.add("--no-playlist");
            args.addAll(List.of("--", link.url()));
            var result = runner.run("yt-dlp", args, Duration.ofSeconds(90), () -> false);
            var videos = new ArrayList<Video>();
            boolean partial = result.truncated() || result.outcome() != ProcessRunner.Outcome.EXITED
                || !Integer.valueOf(0).equals(result.exitCode()) || result.stderr().contains("ERROR:");
            for (String line : result.stdout().lines().toList()) {
                try { videos.add(video(mapper.readTree(line))); }
                catch (RuntimeException ignored) { partial = true; }
            }
            if (!link.playlist() && (partial || videos.stream().noneMatch(v -> link.id().equals(v.id())))) {
                return new Batch(List.of(), false, false);
            }
            return new Batch(videos, link.playlist() && partial, videos.size() > 500 || result.truncated());
        }
    }

    Path extractAudio(String id, Path workspace, java.util.function.BooleanSupplier cancelled) throws IOException, InterruptedException {
        if (!YouTubeLink.videoId(id)) throw new IllegalArgumentException("INVALID_VIDEO_ID");
        long limit = 1024L * 1024 * 1024;
        Path output = workspace.resolve("source.media");
        try (var proxy = new RestrictedProxy()) {
            var runner = new ProcessRunner(Map.of("yt-dlp", media.resolve("yt-dlp.exe")), workspace);
            var args = List.of("--ignore-config", "--no-plugin-dirs", "--no-cache-dir", "--no-remote-components",
                "--no-js-runtimes", "--js-runtimes", "deno:" + media.resolve("deno/deno.exe"),
                "--no-playlist", "--use-extractors", "youtube", "--no-progress", "--no-overwrites",
                "--no-continue", "--fixup", "never", "--socket-timeout", "12", "--retries", "1",
                "--proxy", "http://127.0.0.1:" + proxy.address().getPort(), "--max-filesize", "1G",
                "-f", "bestaudio[protocol=https]/best[protocol=https]", "-o", output.getFileName().toString(),
                "--", new YouTubeLink(id, false).url());
            var result = runner.run("yt-dlp", args, Duration.ofMinutes(10), () -> cancelled.getAsBoolean() || oversized(workspace, limit));
            if (result.outcome() != ProcessRunner.Outcome.EXITED || !Integer.valueOf(0).equals(result.exitCode())
                || !Files.isRegularFile(output, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                || Files.size(output) == 0 || Files.size(output) > limit) {
                throw new IOException(result.outcome() == ProcessRunner.Outcome.TIMED_OUT ? "SOURCE_TIMEOUT" : "SOURCE_EXTRACTION_FAILED");
            }
            return output;
        }
    }

    private static boolean oversized(Path directory, long limit) {
        try (var files = Files.list(directory)) {
            long size = 0;
            for (var file : files.toList()) {
                if (Files.exists(file)) size += Files.size(file);
                if (size > limit) return true;
            }
            return false;
        } catch (java.nio.file.NoSuchFileException e) {
            return false; // The extractor may rename its temporary file between enumeration and measurement.
        } catch (IOException e) {
            return true;
        }
    }

    Video video(JsonNode node) {
        String availability = string(node, "availability");
        if (Set.of("private", "premium_only", "subscriber_only", "needs_auth").contains(availability == null ? "" : availability)) {
            return new Video(null, null, null, null, null, null, null);
        }
        String title = string(node, "title");
        String channel = Optional.ofNullable(string(node, "channel")).orElseGet(() -> string(node, "uploader"));
        var metadata = new LinkedHashMap<String, Object>();
        put(metadata, "title", Optional.ofNullable(string(node, "track")).orElse(title));
        for (String key : List.of("artist", "album", "genre")) put(metadata, key, string(node, key));
        integer(metadata, "year", node.path("release_year"));
        integer(metadata, "trackNumber", node.path("track_number"));
        double duration = node.path("duration").asDouble(-1);
        double abr = node.path("abr").asDouble(-1);
        URI thumbnail = null;
        String raw = string(node, "thumbnail");
        if (raw != null) {
            try {
                URI uri = URI.create(raw);
                if ("https".equals(uri.getScheme()) && uri.getPort() == -1 && uri.getRawUserInfo() == null
                    && RestrictedProxy.allowedHost(uri.getHost())) thumbnail = uri;
            } catch (IllegalArgumentException ignored) { }
        }
        return new Video(string(node, "id"), title, channel,
            Double.isFinite(duration) && duration >= 0 ? Math.round(duration * 1000) : null,
            thumbnail, metadata.isEmpty() ? null : Map.copyOf(metadata), abr > 0 && Double.isFinite(abr) ? abr : null);
    }

    private static String string(JsonNode node, String key) {
        var value = node.path(key);
        if (!value.isString()) return null;
        String text = value.asString().strip();
        return text.isEmpty() || text.equals("NA") ? null : text.substring(0, Math.min(2048, text.length()));
    }
    private static void put(Map<String, Object> metadata, String key, String value) {
        if (value != null) metadata.put(key, value);
    }
    private static void integer(Map<String, Object> metadata, String key, JsonNode value) {
        if (value.isIntegralNumber() && value.canConvertToInt() && value.asInt() > 0) metadata.put(key, value.asInt());
    }

    @Override public Thumbnail thumbnail(URI uri) throws Exception {
        if (!imageSlots.tryAcquire()) return null;
        try (var proxy = new RestrictedProxy()) {
            var connection = (HttpURLConnection) uri.toURL().openConnection(new Proxy(Proxy.Type.HTTP, proxy.address()));
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(5_000);
            try {
                if (connection.getResponseCode() != 200 || connection.getContentLengthLong() > MAX_IMAGE) return null;
                try (var input = connection.getInputStream()) {
                    byte[] bytes = input.readNBytes(MAX_IMAGE + 1);
                    return bytes.length <= MAX_IMAGE ? validateImage(bytes) : null;
                }
            } finally { connection.disconnect(); }
        } finally { imageSlots.release(); }
    }

    Thumbnail validateImage(byte[] bytes) throws IOException {
        try (var image = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) return null;
            var reader = readers.next();
            try {
                String type = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("jpeg", "png").contains(type)) return null;
                reader.setInput(image);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 4_000_000) return null;
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(reader.read(0), type, output) || output.size() > MAX_IMAGE) return null;
                return new Thumbnail(output.toByteArray(), "image/" + type);
            } finally { reader.dispose(); }
        }
    }
}
