package io.youfy.foundation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
class WindowsJobTest {
    @TempDir Path directory;

    @Test
    void abruptJvmExitClosesTheJobAndStopsItsDescendant() throws Exception {
        Path pidFile = directory.resolve("job-child.pid");
        var parent = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java.exe").toString(),
            "-cp", System.getProperty("java.class.path"), WindowsJobFixture.class.getName(), pidFile.toString())
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        ProcessHandle child = null;
        try {
            for (int attempt = 0; attempt < 100 && parent.isAlive() &&
                (!Files.exists(pidFile) || Files.size(pidFile) == 0); attempt++) Thread.sleep(100);
            assertTrue(Files.exists(pidFile), "The fixture must create a child after joining the job");
            child = ProcessHandle.of(Long.parseLong(Files.readString(pidFile))).orElseThrow();
            assertTrue(child.isAlive());
            parent.destroyForcibly();
            assertTrue(parent.waitFor(5, TimeUnit.SECONDS));
            child.onExit().get(5, TimeUnit.SECONDS);
            assertFalse(child.isAlive());
        } finally {
            if (parent.isAlive()) parent.destroyForcibly();
            if (child != null && child.isAlive()) child.destroyForcibly();
        }
    }
}
