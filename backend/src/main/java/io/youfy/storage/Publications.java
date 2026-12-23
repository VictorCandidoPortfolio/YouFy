package io.youfy.storage;

import io.youfy.foundation.DatabaseWrites;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.WRITE;

@Service
public class Publications {
    private final PublicationStore store;
    private final DatabaseWrites writes;
    private final Map<UUID, StoragePaths.Destination> grants = new LinkedHashMap<>();
    private final Path temporary;
    private final StorageBudget budget;

    public record Prepared(UUID taskId, StoragePaths.Destination root, StoragePaths.Stage stage, Path target, long size, String digest,
                           StorageBudget.Lease lease) {}
    public record Choice(String status, UUID grantId, String displayPath, String code) {}

    Publications(PublicationStore store, DatabaseWrites writes, @Value("${youfy.data-dir}") String data, StorageBudget budget) {
        this.store = store;
        this.writes = writes;
        temporary = Path.of(data).resolve("tmp");
        this.budget = budget;
    }

    public void reapWorkspaces() {
        try { StoragePaths.reapWorkspaces(temporary); }
        catch (IOException error) { LoggerFactory.getLogger(Publications.class).warn("Não foi possível acessar os temporários locais."); }
    }

    public Choice choose(Path path) {
        try {
            var destination = StoragePaths.checkDestination(path);
            UUID id = UUID.randomUUID();
            synchronized (grants) {
                if (grants.size() >= 256) grants.remove(grants.keySet().iterator().next());
                grants.put(id, destination);
            }
            return new Choice("selected", id, path.toString(), null);
        } catch (StoragePaths.Failure error) {
            return new Choice("rejected", null, null, error.getMessage());
        } catch (IOException | RuntimeException error) {
            return new Choice("rejected", null, null, "DESTINATION_UNAVAILABLE");
        }
    }

    /** Keep a server-side snapshot so queued work can resume after the renderer or backend exits. */
    public ObjectNode configuration(JsonNode input, String title, String videoId, StoragePaths.Destination fallback) {
        var grant = input.path("destinationGrantId");
        var destination = grant.isMissingNode() ? fallback : granted(grant.asString(""));
        if (destination == null) throw new IllegalArgumentException("DESTINATION_REQUIRED");
        var name = input.path("fileName");
        if (!name.isMissingNode() && (!name.isString() || name.asString().length() > 240)) {
            throw new IllegalArgumentException("INVALID_FILE_NAME");
        }
        return snapshot(input, title, videoId, destination, name);
    }

    public StoragePaths.Destination granted(String raw) {
        UUID id;
        try { id = UUID.fromString(raw); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("DESTINATION_UNAVAILABLE"); }
        if (!id.toString().equalsIgnoreCase(raw)) throw new IllegalArgumentException("DESTINATION_UNAVAILABLE");
        StoragePaths.Destination destination;
        synchronized (grants) { destination = grants.get(id); }
        if (destination == null) throw new IllegalArgumentException("DESTINATION_UNAVAILABLE");
        return destination;
    }

    public StoragePaths.Destination musicDestination(Path music) throws IOException {
        return StoragePaths.checkDestination(StoragePaths.outputDirectory(StoragePaths.checkDestination(music), List.of("YouFy")));
    }

    private ObjectNode snapshot(JsonNode input, String title, String videoId, StoragePaths.Destination destination, JsonNode name) {
        var metadata = input.path("metadata");
        String artist = metadata.path("artist").asString(null);
        String album = metadata.path("album").asString(null);
        if ((metadata.has("artist") && !metadata.path("artist").isString())
            || (metadata.has("album") && !metadata.path("album").isString())) throw new IllegalArgumentException("INVALID_CONFIGURATION");
        ObjectNode configuration = ((ObjectNode) input).deepCopy();
        configuration.put("storagePath", destination.path().toString());
        configuration.put("storageIdentity", destination.identity());
        configuration.put("storageName", StoragePaths.audioName(name.asString(null), title, videoId));
        configuration.put("storageArtist", StoragePaths.segment(artist, ""));
        configuration.put("storageAlbum", StoragePaths.segment(album, ""));
        return configuration;
    }

    public void verifyDestination(JsonNode configuration) throws IOException {
        verifyDestination(destination(configuration));
    }

    public void verifyDestination(StoragePaths.Destination destination) throws IOException {
        if (!StoragePaths.checkDestination(destination.path()).equals(destination)) throw new StoragePaths.Failure("DESTINATION_UNAVAILABLE");
    }

    public Prepared prepare(UUID task, JsonNode configuration, Path audio, BooleanSupplier cancelled) throws IOException {
        var root = destination(configuration);
        var segments = new ArrayList<String>();
        if (configuration.path("organizeByArtistAlbum").asBoolean()) {
            for (String field : List.of("storageArtist", "storageAlbum")) {
                String segment = configuration.path(field).asString();
                if (!segment.isBlank()) segments.add(segment);
            }
        }
        Path parent = StoragePaths.outputDirectory(root, segments);
        Path target = parent.resolve(configuration.path("storageName").asString());
        if (Files.exists(target, NOFOLLOW_LINKS)) throw new StoragePaths.Failure("OUTPUT_COLLISION");
        long size = Files.size(audio);
        if (size <= 0) throw new StoragePaths.Failure("CONVERSION_FAILED");
        var lease = budget.reserve(parent, size);
        StoragePaths.Stage stage;
        try (var base = WindowsFileIdentity.hold(root.path()); var held = WindowsFileIdentity.hold(parent)) {
            if (!root.identity().equals(base.identity())) throw new StoragePaths.Failure("DESTINATION_UNAVAILABLE");
            stage = StoragePaths.createStage(parent);
        } catch (IOException | RuntimeException error) { lease.close(); throw error; }
        var preparing = new Prepared(task, root, stage, target, size, null, lease);
        try {
            writes.inTransaction(() -> { store.prepare(preparing); return null; });
            var digest = sha256();
            try (var held = WindowsFileIdentity.hold(stage.file())) {
                if (!held.identity().equals(stage.identity())) throw new StoragePaths.Failure("UNSAFE_PATH");
                try (var source = Files.newInputStream(audio); var output = Files.newOutputStream(stage.file(), WRITE, NOFOLLOW_LINKS)) {
                    byte[] buffer = new byte[65536];
                    long written = 0;
                    long nextSpaceCheck = 16L * 1024 * 1024;
                    for (int n; (n = source.read(buffer)) != -1;) {
                        if (cancelled.getAsBoolean()) throw new StoragePaths.Failure("CANCELLED");
                        written += n;
                        if (written > size) throw new StoragePaths.Failure("CONVERSION_FAILED");
                        digest.update(buffer, 0, n);
                        output.write(buffer, 0, n);
                        if (written >= nextSpaceCheck) {
                            StoragePaths.requireSpace(parent, 0);
                            nextSpaceCheck = written + 16L * 1024 * 1024;
                        }
                    }
                    if (written != size) throw new StoragePaths.Failure("CONVERSION_FAILED");
                }
                try (var file = FileChannel.open(stage.file(), WRITE, NOFOLLOW_LINKS)) { file.force(true); }
            }
            return new Prepared(task, root, stage, target, size, HexFormat.of().formatHex(digest.digest()), lease);
        } catch (IOException | RuntimeException e) {
            try { cleanup(preparing); } catch (RuntimeException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
    }

    private static StoragePaths.Destination destination(JsonNode configuration) throws StoragePaths.Failure {
        if (!configuration.path("storagePath").isString()) throw new StoragePaths.Failure("DESTINATION_REQUIRED");
        return new StoragePaths.Destination(Path.of(configuration.path("storagePath").asString()), configuration.path("storageIdentity").asString());
    }

    public boolean reserve(Prepared prepared) { return store.reserve(prepared); }
    public boolean reserved(UUID task) { return store.reserved(task); }
    public List<Prepared> pending() { return store.pending(); }
    public UUID confirm(Prepared prepared) { return store.confirm(prepared); }

    public void publish(Prepared prepared) throws IOException {
        StoragePaths.link(prepared.stage(), prepared.target(), prepared.root());
    }

    public boolean published(Prepared prepared) {
        if (prepared.digest() == null) return false;
        try (var held = WindowsFileIdentity.hold(prepared.target())) {
            if (!held.identity().equals(prepared.stage().identity()) || !Files.isRegularFile(prepared.target(), NOFOLLOW_LINKS)
                || Files.size(prepared.target()) != prepared.size()) return false;
            var digest = sha256();
            try (var input = new java.security.DigestInputStream(Files.newInputStream(prepared.target(), NOFOLLOW_LINKS), digest)) {
                if (input.transferTo(java.io.OutputStream.nullOutputStream()) != prepared.size()) return false;
            }
            return HexFormat.of().formatHex(digest.digest()).equals(prepared.digest());
        } catch (IOException e) { return false; }
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public void cleanup(Prepared prepared) {
        try {
            StoragePaths.cleanup(prepared.stage());
            writes.inTransaction(() -> { store.remove(prepared.taskId()); return null; });
        } catch (IOException e) {
            LoggerFactory.getLogger(Publications.class).warn("Não foi possível limpar staging da tarefa {}", prepared.taskId());
        } finally { if (prepared.lease() != null) prepared.lease().close(); }
    }
}
