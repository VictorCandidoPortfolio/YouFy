package io.youfy.metadata;

import io.youfy.foundation.DatabaseWrites;
import io.youfy.storage.StoragePaths;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
@EnableScheduling
public class Covers {
    static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int MAX_COVERS = 128;
    private static final Duration PREVIEW_LIFETIME = Duration.ofMinutes(30);
    private final Path root;
    private final JdbcTemplate jdbc;
    private final DatabaseWrites writes;

    Covers(JdbcTemplate jdbc, DatabaseWrites writes, @Value("${youfy.data-dir}") String data) {
        this.jdbc = jdbc;
        this.writes = writes;
        root = Path.of(data).resolve("covers");
    }

    synchronized UUID prepare(byte[] bytes, UUID original) throws IOException {
        reap();
        if (jdbc.queryForObject("SELECT count(*) FROM prepared_cover", Integer.class) >= MAX_COVERS) {
            throw new IllegalStateException("COVER_LIMIT");
        }
        var image = decode(bytes);
        // Write a freshly encoded local file so metadata and trailing input bytes are never forwarded to FFmpeg.
        Path directory = StoragePaths.privateDirectory(root, "cover-");
        try {
            Path file = directory.resolve("cover.jpg");
            var rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            var graphics = rgb.createGraphics();
            try { graphics.drawImage(image, 0, 0, java.awt.Color.WHITE, null); }
            finally { graphics.dispose(); }
            try (var output = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW)) {
                if (!ImageIO.write(rgb, "jpeg", output)) throw new IOException("COVER_WRITE_FAILED");
            }
            if (Files.size(file) > MAX_BYTES) throw new IllegalArgumentException("COVER_TOO_LARGE");
            UUID id = UUID.randomUUID();
            writes.inTransaction(() -> jdbc.update("INSERT INTO prepared_cover VALUES(?,?,?,?,?,?,?)",
                id.toString(), directory.getFileName().toString(), "image/jpeg", image.getWidth(), image.getHeight(),
                original == null ? null : original.toString(), Instant.now().toEpochMilli()));
            return id;
        } catch (IOException | RuntimeException error) {
            try { remove(directory); } catch (IOException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    private static BufferedImage decode(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) throw new IllegalArgumentException("INVALID_COVER_IMAGE");
        try (var input = new MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("INVALID_COVER_IMAGE");
            var reader = readers.next();
            try {
                if (!java.util.Set.of("png", "jpeg").contains(reader.getFormatName().toLowerCase(java.util.Locale.ROOT))) {
                    throw new IllegalArgumentException("INVALID_COVER_IMAGE");
                }
                reader.setInput(input, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000L) {
                    throw new IllegalArgumentException("COVER_DIMENSIONS");
                }
                return reader.read(0);
            } finally { reader.dispose(); }
        } catch (IOException | RuntimeException error) {
            if (error instanceof IllegalArgumentException invalid && "COVER_DIMENSIONS".equals(invalid.getMessage())) throw invalid;
            throw new IllegalArgumentException("INVALID_COVER_IMAGE");
        }
    }

    public UUID validate(JsonNode payload, UUID item) {
        String source = payload.path("coverSource").asString("");
        if (!payload.has("coverSource") && !payload.has("coverId")) return null;
        if (!payload.path("coverSource").isString() || !java.util.Set.of("original", "local").contains(source)) {
            throw new IllegalArgumentException("INVALID_COVER_SOURCE");
        }
        UUID cover;
        String raw = payload.path("coverId").asString("");
        try { cover = UUID.fromString(raw); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("COVER_UNAVAILABLE"); }
        if (!cover.toString().equalsIgnoreCase(raw) || jdbc.queryForObject("""
            SELECT count(*) FROM prepared_cover WHERE id=? AND created_at>=?
            AND ((?='local' AND original_item_id IS NULL) OR (?='original' AND original_item_id=?))
            """, Integer.class, cover.toString(), cutoff(), source, source, item.toString()) != 1) {
            throw new IllegalArgumentException("COVER_UNAVAILABLE");
        }
        return cover;
    }

    public void link(UUID task, UUID cover) {
        if (cover != null) jdbc.update("INSERT INTO attempt_cover VALUES(?,?)", task.toString(), cover.toString());
    }

    public void copyLink(UUID previous, UUID task) {
        jdbc.update("INSERT INTO attempt_cover SELECT ?, cover_id FROM attempt_cover WHERE task_id=?", task.toString(), previous.toString());
    }

    public Path copyForTask(UUID task, Path workspace, boolean required) throws IOException {
        if (!required) return null;
        String directory = jdbc.query("""
            SELECT directory FROM prepared_cover JOIN attempt_cover ON cover_id=id WHERE task_id=?
            """, (row, index) -> row.getString(1), task.toString()).stream().findFirst().orElse(null);
        if (directory == null) throw new IOException("COVER_UNAVAILABLE");
        Path file = managed(directory).resolve("cover.jpg");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_BYTES) throw new IOException("COVER_UNAVAILABLE");
        StoragePaths.verifyPrivate(file);
        return Files.copy(file, workspace.resolve("attached-cover.jpg"), LinkOption.NOFOLLOW_LINKS);
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    synchronized void reap() {
        String condition = """
            created_at<? AND NOT EXISTS (
                SELECT 1 FROM attempt_cover JOIN conversion_attempt ON task_id=conversion_attempt.id
                WHERE cover_id=prepared_cover.id AND (status IN ('PENDING','PROCESSING')
                    OR (status='FAILED' AND NOT EXISTS(SELECT 1 FROM conversion_attempt newer WHERE newer.retry_of=task_id))))
            """;
        var expired = writes.inTransaction(() -> {
            long cutoff = cutoff();
            var dirs = jdbc.query("SELECT directory FROM prepared_cover WHERE " + condition, (row, index) -> row.getString(1), cutoff);
            jdbc.update("DELETE FROM prepared_cover WHERE " + condition, cutoff);
            return dirs;
        });
        for (String directory : expired) {
            try { remove(managed(directory)); }
            catch (IOException error) { org.slf4j.LoggerFactory.getLogger(Covers.class).warn("Não foi possível limpar uma capa expirada."); }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    synchronized void recover() {
        reap();
        var referenced = new java.util.HashSet<>(jdbc.queryForList("SELECT directory FROM prepared_cover", String.class));
        try (var directories = Files.newDirectoryStream(root, "cover-*")) {
            for (Path path : directories) {
                String name = path.getFileName().toString();
                if (name.matches("cover-[0-9]+") && !referenced.contains(name) && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                    try { remove(managed(name)); }
                    catch (IOException error) { org.slf4j.LoggerFactory.getLogger(Covers.class).warn("Uma capa órfã ficou pendente de limpeza."); }
                }
            }
        } catch (IOException error) { org.slf4j.LoggerFactory.getLogger(Covers.class).warn("Não foi possível reconciliar a área de capas."); }
    }

    private Path managed(String directory) throws IOException {
        if (!directory.matches("cover-[0-9]+")) throw new IOException("COVER_UNAVAILABLE");
        Path path = root.resolve(directory);
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) StoragePaths.verifyPrivate(path);
        return path;
    }

    private static void remove(Path path) throws IOException {
        Files.deleteIfExists(path.resolve("cover.jpg"));
        Files.deleteIfExists(path);
    }

    private static long cutoff() { return Instant.now().minus(PREVIEW_LIFETIME).toEpochMilli(); }
}
