package io.youfy.storage;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public final class StoragePaths {
    static final long MARGIN = 512L * 1024 * 1024;
    static final long MAX_EXPORT = 2L * 1024 * 1024 * 1024;
    private static final boolean WINDOWS = com.sun.jna.Platform.isWindows();
    private static final String INVALID = "[\\p{Cntrl}<>:\"/\\\\|?*]";
    private static final String RESERVED = "(?i)(CON|PRN|AUX|NUL|CONIN\\$|CONOUT\\$|COM[0-9¹²³]|LPT[0-9¹²³]) *(?:\\..*)?";

    private StoragePaths() {}

    public static boolean resultAvailable(Path path, long size, String identity) {
        try (var held = openResult(path, size, identity)) { return true; }
        catch (IOException error) { return false; }
    }

    static WindowsFileIdentity.HeldPath openResult(Path path, long size, String identity) throws IOException {
        if (!WINDOWS) throw new Failure("FILE_MISSING");
        WindowsFileIdentity.HeldPath held;
        try { held = WindowsFileIdentity.hold(path); }
        catch (IOException error) { throw new Failure("FILE_MISSING"); }
        try {
            if (held.identity().equals(identity) && Files.isRegularFile(path, NOFOLLOW_LINKS)
                && Files.size(path) == size && Files.isReadable(path)) return held;
        } catch (IOException ignored) { }
        held.close();
        throw new Failure("FILE_MISSING");
    }

    public record Destination(Path path, String identity) {}
    record Stage(Path directory, String directoryIdentity, String identity) {
        Path file() { return directory.resolve("candidate"); }
    }

    public static final class Failure extends IOException {
        public Failure(String code) { super(code); }
    }

    static Destination checkDestination(Path path) throws IOException {
        return checkDestination(path, StoragePaths::qualifiedVolume);
    }

    @FunctionalInterface
    interface VolumeQualification { boolean supports(Path path) throws IOException; }

    static Destination checkDestination(Path path, VolumeQualification qualification) throws IOException {
        if (!path.isAbsolute() || !path.normalize().equals(path) || !Files.isDirectory(path, NOFOLLOW_LINKS)) {
            throw new Failure("DESTINATION_UNAVAILABLE");
        }
        if (!Files.isWritable(path)) throw new Failure("DESTINATION_NOT_WRITABLE");
        if (!qualification.supports(path)) {
            // Check actual write access even when the writable volume is not qualified.
            Path probe;
            try { probe = Files.createTempFile(path, ".youfy-probe-", ".tmp"); }
            catch (AccessDeniedException e) { throw new Failure("DESTINATION_NOT_WRITABLE"); }
            Files.delete(probe);
            throw new Failure("DESTINATION_VOLUME_UNSUPPORTED");
        }
        try (var held = WindowsFileIdentity.hold(path)) {
            requireSpace(path, 0);
            Path probe = privateDirectory(path, ".youfy-probe-");
            try {
                Path file = Files.createFile(probe.resolve("candidate"));
                Path link = probe.resolve("link");
                try {
                    Files.createLink(link, file);
                    if (!Files.isSameFile(link, file)) throw new Failure("DESTINATION_VOLUME_UNSUPPORTED");
                } catch (IOException | UnsupportedOperationException e) {
                    throw new Failure("DESTINATION_VOLUME_UNSUPPORTED");
                } finally { Files.deleteIfExists(link); Files.deleteIfExists(file); }
            } finally { Files.delete(probe); }
            return new Destination(path, held.identity());
        } catch (AccessDeniedException e) {
            throw new Failure("DESTINATION_NOT_WRITABLE");
        }
    }

    private static boolean qualifiedVolume(Path path) throws IOException {
        return WINDOWS && path.toString().matches("(?s)^[A-Za-z]:\\\\.*") && WindowsFileIdentity.localVolume(path.getRoot())
            && Files.getFileStore(path).type().equalsIgnoreCase("NTFS");
    }

    static String identity(Path path) throws IOException {
        if (WINDOWS) {
            try (var held = WindowsFileIdentity.hold(path)) { return held.identity(); }
        }
        var id = Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS).fileKey();
        if (id == null || Files.isSymbolicLink(path)) throw new Failure("UNSAFE_PATH");
        return id.toString();
    }

    public static Path privateDirectory(Path parent, String prefix) throws IOException {
        if (!WINDOWS) {
            if (!Files.getFileStore(parent).supportsFileAttributeView(PosixFileAttributeView.class)) {
                throw new Failure("TEMPORARY_PROTECTION_FAILED");
            }
            return Files.createTempDirectory(parent, prefix, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        }
        var principal = parent.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(System.getProperty("user.name"));
        Path directory = Files.createTempDirectory(parent, prefix, acl(principal, true));
        try {
            verifyPrivate(directory);
            // Verify the ACL actually inherited by ordinary subprocess output before it can contain data.
            Path probe = Files.createFile(directory.resolve("permission-probe"));
            try { verifyPrivate(probe); } finally { Files.deleteIfExists(probe); }
            return directory;
        } catch (IOException | RuntimeException error) {
            Files.deleteIfExists(directory);
            throw new Failure("TEMPORARY_PROTECTION_FAILED");
        }
    }

    private static FileAttribute<List<AclEntry>> acl(UserPrincipal owner, boolean inheritable) {
        var entry = AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(owner)
            .setPermissions(EnumSet.allOf(AclEntryPermission.class));
        if (inheritable) entry.setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT);
        var entries = List.of(entry.build());
        return new FileAttribute<>() {
            public String name() { return "acl:acl"; }
            public List<AclEntry> value() { return entries; }
        };
    }

    public static void verifyPrivate(Path path) throws IOException {
        if (WINDOWS) {
            identity(path);
            var view = Files.getFileAttributeView(path, AclFileAttributeView.class, NOFOLLOW_LINKS);
            if (view == null) throw new Failure("TEMPORARY_PROTECTION_FAILED");
            var owner = view.getOwner();
            var acl = view.getAcl();
            if (acl.stream().noneMatch(entry -> entry.type() == AclEntryType.ALLOW && entry.principal().equals(owner))
                || acl.stream().anyMatch(entry -> entry.type() == AclEntryType.ALLOW && !entry.principal().equals(owner))) {
                throw new Failure("TEMPORARY_PROTECTION_FAILED");
            }
        } else {
            String mode = PosixFilePermissions.toString(Files.getPosixFilePermissions(path, NOFOLLOW_LINKS));
            if (!mode.substring(3).equals("------")) throw new Failure("TEMPORARY_PROTECTION_FAILED");
        }
    }

    static void reapWorkspaces(Path parent) throws IOException {
        try (var list = Files.newDirectoryStream(parent, path -> path.getFileName().toString().matches("(?:conversion|zip)-[0-9]+"))) {
            for (Path directory : list) {
                try {
                    if (!Files.isDirectory(directory, NOFOLLOW_LINKS)) continue;
                    String directoryId = identity(directory);
                    verifyPrivate(directory);
                    try (var entries = Files.newDirectoryStream(directory)) {
                        for (Path file : entries) {
                            if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) continue;
                            verifyPrivate(file);
                            if (WINDOWS) WindowsFileIdentity.delete(file, identity(file));
                            else Files.delete(file);
                        }
                    }
                    if (WINDOWS) WindowsFileIdentity.delete(directory, directoryId);
                    else Files.delete(directory);
                } catch (IOException error) {
                    org.slf4j.LoggerFactory.getLogger(StoragePaths.class).warn("Um diretório temporário não pôde ser reconciliado.");
                }
            }
        }
    }

    static Stage createStage(Path parent) throws IOException {
        Path directory = privateDirectory(parent, ".youfy-stage-");
        Path file = directory.resolve("candidate");
        try {
            Files.createFile(file);
            verifyPrivate(file);
            return new Stage(directory, identity(directory), identity(file));
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
            throw e;
        }
    }

    static void cleanup(Stage stage) throws IOException {
        if (!Files.exists(stage.directory(), NOFOLLOW_LINKS)) return;
        if (!stage.directoryIdentity().equals(identity(stage.directory()))) throw new Failure("UNSAFE_PATH");
        if (Files.exists(stage.file(), NOFOLLOW_LINKS)) {
            if (!stage.identity().equals(identity(stage.file()))) throw new Failure("UNSAFE_PATH");
            if (WINDOWS) WindowsFileIdentity.delete(stage.file(), stage.identity());
            else Files.delete(stage.file());
        }
        if (WINDOWS) WindowsFileIdentity.delete(stage.directory(), stage.directoryIdentity());
        else Files.delete(stage.directory());
    }

    static void link(Stage stage, Path target, Destination root) throws IOException {
        if (!target.normalize().startsWith(root.path()) || !target.getParent().equals(stage.directory().getParent())) {
            throw new Failure("UNSAFE_PATH");
        }
        try (var base = WindowsFileIdentity.hold(root.path());
             var parent = WindowsFileIdentity.hold(target.getParent());
             var staging = WindowsFileIdentity.hold(stage.directory());
             var candidate = WindowsFileIdentity.hold(stage.file())) {
            if (!root.identity().equals(base.identity()) || !stage.identity().equals(candidate.identity())
                || !stage.directoryIdentity().equals(staging.identity())
                || !Files.isRegularFile(stage.file(), NOFOLLOW_LINKS)) throw new Failure("UNSAFE_PATH");
            try { Files.createLink(target, stage.file()); }
            catch (FileAlreadyExistsException e) { throw new Failure("OUTPUT_COLLISION"); }
        }
    }

    static Path outputDirectory(Destination root, List<String> segments) throws IOException {
        try (var base = WindowsFileIdentity.hold(root.path())) {
            if (!root.identity().equals(base.identity())) throw new Failure("DESTINATION_UNAVAILABLE");
            Path current = root.path();
            for (String segment : segments) {
                try (var held = WindowsFileIdentity.hold(current)) {
                    current = current.resolve(segment);
                    try { Files.createDirectory(current); } catch (FileAlreadyExistsException ignored) { }
                    try (var child = WindowsFileIdentity.hold(current)) {
                        if (!Files.isDirectory(current, NOFOLLOW_LINKS)) throw new Failure("UNSAFE_PATH");
                    }
                }
            }
            return current;
        }
    }

    static void requireSpace(Path directory, long bytes) throws IOException {
        if (bytes < 0 || Files.getFileStore(directory).getUsableSpace() - MARGIN < bytes) {
            throw new Failure("INSUFFICIENT_STORAGE");
        }
    }

    static String segment(String name, String fallback) {
        String clean = name == null ? "" : name.replaceAll(INVALID, "_").strip().replaceAll("[ .]+$", "");
        if (clean.length() > 100) clean = clean.substring(0, clean.offsetByCodePoints(0, Math.min(75, clean.codePointCount(0, clean.length()))));
        clean = clean.strip().replaceAll("[ .]+$", "");
        return clean.isEmpty() || clean.matches(RESERVED) ? fallback : clean;
    }

    static String audioName(String requested, String title, String fallback) {
        if (requested == null || requested.isBlank()) return segment(title, fallback) + ".mp3";
        if (requested.matches("(?s).*[/\\\\:].*") || requested.equals("..") || requested.equals(".")
            || requested.strip().matches(RESERVED)) throw new IllegalArgumentException("INVALID_FILE_NAME");
        String stem = requested.strip();
        if (stem.toLowerCase(Locale.ROOT).endsWith(".mp3")) stem = stem.substring(0, stem.length() - 4);
        return segment(stem, fallback) + ".mp3";
    }
}
