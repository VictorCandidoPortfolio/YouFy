package io.youfy.metadata;

import io.youfy.YouFyApplication;
import io.youfy.foundation.DatabaseWrites;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

class CoverStorageTest {
    @TempDir Path root;

    @Test void retainsExpiredCoverForFailedAttemptAndTransfersLinkOnRetry() throws Exception {
        try (var context = new SpringApplicationBuilder(YouFyApplication.class).web(WebApplicationType.NONE)
            .run("--youfy.data-dir=" + root)) {
            var covers = context.getBean(Covers.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            var writes = context.getBean(DatabaseWrites.class);
            var png = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8, 6, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", png);
            UUID id = covers.prepare(png.toByteArray(), null);
            UUID unused = covers.prepare(png.toByteArray(), null);
            UUID first = UUID.randomUUID();
            UUID retry = UUID.randomUUID();
            writes.inTransaction(() -> {
                task(jdbc, first, "FAILED", null);
                covers.link(first, id);
                jdbc.update("UPDATE prepared_cover SET created_at=0");
                return null;
            });
            covers.reap();
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM prepared_cover WHERE id=?", Integer.class, unused.toString()));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM prepared_cover WHERE id=?", Integer.class, id.toString()));
            writes.inTransaction(() -> {
                task(jdbc, retry, "PENDING", first);
                covers.copyLink(first, retry);
                return null;
            });
            covers.reap();
            var workspace = io.youfy.storage.StoragePaths.privateDirectory(root, "fixture-");
            assertTrue(Files.exists(covers.copyForTask(retry, workspace, true)));
            writes.inTransaction(() -> jdbc.update("UPDATE conversion_attempt SET status='COMPLETED' WHERE id=?", retry.toString()));
            covers.reap();
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM prepared_cover", Integer.class));
            try (var entries = Files.list(root.resolve("covers"))) { assertEquals(0, entries.count()); }
        }
    }

    private static void task(JdbcTemplate jdbc, UUID id, String state, UUID retryOf) {
        jdbc.update("""
            INSERT INTO conversion_attempt(id,video_id,source_url,quality,configuration,status,progress,version,created_at,retry_of)
            VALUES(?,'abcdefghijk','https://youtu.be/abcdefghijk',128,'{}',?,0,1,'2026-12-22',?)
            """, id.toString(), state, retryOf == null ? null : retryOf.toString());
    }
}
