package io.youfy.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class StoragePathsTest {
    @TempDir Path root;

    @Test void normalizesTitlesAndRejectsPathExpressions() {
        assertEquals("Música _.mp3", StoragePaths.audioName(null, "Música ?", "video"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.audioName("../outside", null, "video"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.audioName("CON.mp3", null, "video"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.audioName("x:stream", null, "video"));
    }

    @Test @EnabledOnOs(OS.WINDOWS) void publishesWithoutReplacingAndVerifiesIdentityAndAcl() throws Exception {
        var selected = StoragePaths.checkDestination(root);
        var stage = StoragePaths.createStage(selected.path());
        Files.writeString(stage.file(), "new");
        StoragePaths.verifyPrivate(stage.directory());
        StoragePaths.verifyPrivate(stage.file());
        Path destination = root.resolve("result.mp3");
        Files.writeString(destination, "old");
        assertThrows(java.io.IOException.class, () -> StoragePaths.link(stage, destination, selected));
        assertEquals("old", Files.readString(destination));
        Path alternate = root.resolve("alternate.mp3");
        StoragePaths.link(stage, alternate, selected);
        assertEquals(stage.identity(), StoragePaths.identity(alternate));
        StoragePaths.cleanup(stage);
        assertEquals("new", Files.readString(alternate));
        assertFalse(Files.exists(stage.directory()));
    }

    @Test @EnabledOnOs(OS.WINDOWS) void distinguishesUnqualifiedWritableVolumeFromDeniedAccessAndLackOfSpace() throws Exception {
        assertEquals("DESTINATION_VOLUME_UNSUPPORTED", assertThrows(StoragePaths.Failure.class,
            () -> StoragePaths.checkDestination(root, path -> false)).getMessage());
        assertEquals("INSUFFICIENT_STORAGE", assertThrows(StoragePaths.Failure.class,
            () -> StoragePaths.requireSpace(root, Long.MAX_VALUE)).getMessage());
        Path denied = Files.createDirectory(root.resolve("denied"));
        var view = Files.getFileAttributeView(denied, AclFileAttributeView.class);
        var original = view.getAcl();
        var acl = new ArrayList<>(original);
        acl.addFirst(AclEntry.newBuilder().setType(AclEntryType.DENY).setPrincipal(view.getOwner())
            .setPermissions(AclEntryPermission.ADD_FILE, AclEntryPermission.ADD_SUBDIRECTORY).build());
        view.setAcl(acl);
        try {
            assertEquals("DESTINATION_NOT_WRITABLE", assertThrows(StoragePaths.Failure.class,
                () -> StoragePaths.checkDestination(denied)).getMessage());
            assertThrows(java.io.IOException.class, () -> StoragePaths.privateDirectory(denied, "conversion-"));
            try (var files = Files.list(denied)) { assertEquals(0, files.count()); }
        } finally { view.setAcl(original); }
    }

    @Test @EnabledOnOs(OS.WINDOWS) void rejectsJunctionsInTheDestinationChain() throws Exception {
        Path real = Files.createDirectory(root.resolve("real"));
        Path junction = root.resolve("junction");
        var mkdir = new ProcessBuilder("cmd.exe", "/d", "/c", "mklink", "/J", junction.toString(), real.toString()).start();
        assertEquals(0, mkdir.waitFor(), new String(mkdir.getErrorStream().readAllBytes()));
        assertThrows(java.io.IOException.class, () -> StoragePaths.checkDestination(junction));
        assertThrows(java.io.IOException.class, () -> StoragePaths.outputDirectory(StoragePaths.checkDestination(root), java.util.List.of("junction")));
        Files.delete(junction);
    }
}
