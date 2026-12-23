package io.youfy.settings;

import io.youfy.foundation.DatabaseWrites;
import io.youfy.storage.Publications;
import io.youfy.storage.StoragePaths;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class Settings {
    public static final int MAX_CONCURRENT = 4;
    public record Changed() {}
    public record Preferences(int quality, int maxConcurrent, StoragePaths.Destination destination) {}
    private final JdbcTemplate jdbc;
    private final DatabaseWrites writes;
    private final Publications publications;
    private final ApplicationEventPublisher events;

    Settings(JdbcTemplate jdbc, DatabaseWrites writes, Publications publications, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.writes = writes;
        this.publications = publications;
        this.events = events;
    }

    public Preferences current() {
        return jdbc.queryForObject("SELECT * FROM local_settings WHERE id=1", (row, index) -> {
            String path = row.getString("destination_path");
            return new Preferences(row.getInt("quality"), row.getInt("max_concurrent"),
                path == null ? null : new StoragePaths.Destination(Path.of(path), row.getString("destination_identity")));
        });
    }

    Preferences save(int quality, int maxConcurrent, String grant) {
        var destination = grant == null ? null : publications.granted(grant);
        if (destination != null) {
            try { publications.verifyDestination(destination); }
            catch (IOException error) { throw new IllegalArgumentException("DESTINATION_UNAVAILABLE"); }
        }
        var saved = writes.inTransaction(() -> {
            jdbc.update("UPDATE local_settings SET quality=?, max_concurrent=? WHERE id=1", quality, maxConcurrent);
            if (destination != null) saveDestination(destination);
            return current();
        });
        events.publishEvent(new Changed());
        return saved;
    }

    public void initializeMusicFolder(String music) {
        if (music.isBlank() || current().destination() != null) return;
        StoragePaths.Destination destination;
        try { destination = publications.musicDestination(Path.of(music)); }
        catch (IOException | RuntimeException error) { return; }
        writes.inTransaction(() -> {
            if (current().destination() == null) saveDestination(destination);
            return null;
        });
    }

    private void saveDestination(StoragePaths.Destination destination) {
        jdbc.update("UPDATE local_settings SET destination_path=?, destination_identity=? WHERE id=1",
            destination.path().toString(), destination.identity());
    }
}
