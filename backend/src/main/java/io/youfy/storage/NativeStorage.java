package io.youfy.storage;

import io.youfy.foundation.DatabaseWrites;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Only DesktopBootstrap calls this component. No HTTP route can submit a native path. */
@Component
public class NativeStorage {
    private record Export(StoragePaths.Stage stage, StoragePaths.Destination root, Path target, long bytes,
                          WindowsFileIdentity.HeldPath held, StorageBudget.Lease lease) {}
    private final Map<UUID, Export> exports = new HashMap<>();
    private final Publications publications;
    private final JdbcTemplate jdbc;
    private final DatabaseWrites writes;
    private final StorageBudget budget;

    NativeStorage(Publications publications, JdbcTemplate jdbc, DatabaseWrites writes, StorageBudget budget) {
        this.publications = publications;
        this.jdbc = jdbc;
        this.writes = writes;
        this.budget = budget;
    }

    public synchronized Map<String, ?> command(JsonNode request) {
        try {
            return switch (request.path("type").asString()) {
                case "chooseDestination" -> choice(publications.choose(Path.of(request.path("path").asString())));
                case "prepareExport" -> prepare(UUID.fromString(request.path("exportId").asString()),
                    Path.of(request.path("path").asString()), request.path("bytes").asLong(-1));
                case "commitExport" -> commit(UUID.fromString(request.path("exportId").asString()));
                case "abortExport" -> {
                    abort(UUID.fromString(request.path("exportId").asString()));
                    yield Map.of("status", "aborted");
                }
                default -> rejected("DESTINATION_UNAVAILABLE");
            };
        } catch (StoragePaths.Failure failure) { return rejected(failure.getMessage()); }
        catch (IOException | RuntimeException error) { return rejected("DESTINATION_UNAVAILABLE"); }
    }

    private static Map<String, ?> choice(Publications.Choice choice) {
        return choice.status().equals("selected")
            ? Map.of("status", "selected", "grantId", choice.grantId(), "displayPath", choice.displayPath()) : rejected(choice.code());
    }

    private Map<String, ?> prepare(UUID id, Path path, long bytes) throws IOException {
        if (exports.containsKey(id) || exports.size() >= 2 || bytes <= 0 || bytes > StoragePaths.MAX_EXPORT || !path.isAbsolute()
            || !path.normalize().equals(path) || path.getParent() == null) return rejected("DESTINATION_UNAVAILABLE");
        String filename = path.getFileName().toString();
        if (!filename.equals(StoragePaths.segment(filename, ""))) return rejected("INVALID_FILE_NAME");
        var root = StoragePaths.checkDestination(path.getParent());
        if (Files.exists(path, NOFOLLOW_LINKS)) return rejected("OUTPUT_COLLISION");
        var lease = budget.reserve(root.path(), bytes);
        StoragePaths.Stage stage;
        try (var held = WindowsFileIdentity.hold(root.path())) {
            if (!root.identity().equals(held.identity())) throw new StoragePaths.Failure("DESTINATION_UNAVAILABLE");
            stage = StoragePaths.createStage(root.path());
        } catch (IOException | RuntimeException error) { lease.close(); throw error; }
        WindowsFileIdentity.HeldPath held = null;
        try {
            held = WindowsFileIdentity.hold(stage.file());
            if (!held.identity().equals(stage.identity())) throw new StoragePaths.Failure("UNSAFE_PATH");
            writes.inTransaction(() -> jdbc.update("INSERT INTO native_export_stage VALUES(?,?,?,?)", id.toString(),
                stage.directory().toString(), stage.directoryIdentity(), stage.identity()));
        } catch (IOException | RuntimeException error) {
            if (held != null) held.close();
            try { StoragePaths.cleanup(stage); } finally { lease.close(); }
            throw error;
        }
        exports.put(id, new Export(stage, root, path, bytes, held, lease));
        return Map.of("status", "prepared", "exportId", id, "candidate", stage.file().toString());
    }

    private Map<String, ?> commit(UUID id) throws IOException {
        var export = exports.get(id);
        if (export == null) return rejected("DESTINATION_UNAVAILABLE");
        try {
            if (Files.size(export.stage().file()) != export.bytes()) return rejected("INCOMPLETE_EXPORT");
            StoragePaths.verifyPrivate(export.stage().file());
            StoragePaths.link(export.stage(), export.target(), export.root());
            return Map.of("status", "saved");
        } finally { abort(id); }
    }

    private void abort(UUID id) {
        var export = exports.remove(id);
        if (export != null) {
            export.held().close();
            try { cleanup(id.toString(), export.stage()); } finally { export.lease().close(); }
        }
    }

    private void cleanup(String id, StoragePaths.Stage stage) {
        try {
            StoragePaths.cleanup(stage);
            writes.inTransaction(() -> jdbc.update("DELETE FROM native_export_stage WHERE id=?", id));
        } catch (IOException error) {
            org.slf4j.LoggerFactory.getLogger(NativeStorage.class).warn("Exportação {} tem staging pendente de limpeza", id);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void recover() {
        var pending = jdbc.query("SELECT * FROM native_export_stage", (row, index) -> Map.entry(row.getString("id"),
            new StoragePaths.Stage(Path.of(row.getString("staging_directory")), row.getString("staging_identity"),
                row.getString("candidate_identity"))));
        pending.forEach(entry -> cleanup(entry.getKey(), entry.getValue()));
    }

    @EventListener(ContextClosedEvent.class)
    synchronized void close() {
        for (var id : java.util.List.copyOf(exports.keySet())) abort(id);
    }

    private static Map<String, ?> rejected(String code) { return Map.of("status", "rejected", "code", code); }
}
