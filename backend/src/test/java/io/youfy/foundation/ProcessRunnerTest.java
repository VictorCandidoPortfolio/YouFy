package io.youfy.foundation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ProcessRunnerTest {
    @TempDir Path folder;
    private final Path java = Path.of(System.getProperty("java.home"), "bin",
        System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toAbsolutePath();

    @Test
    void capturesBothStreamsAndExitAndBoundsOutput() throws Exception {
        var runner = new ProcessRunner(Map.of("fixture", java), folder);
        assertThrows(IllegalArgumentException.class, () -> runner.run("unknown", args("report"),
            Duration.ofSeconds(10), () -> false));
        var result = runner.run("fixture", args("report"), Duration.ofSeconds(15), () -> false);
        assertEquals(7, result.exitCode());
        assertEquals(true, result.jsonOutput().get("fixture").asBoolean());
        assertTrue(result.stderr().contains("fixture diagnostic"));
        var overflow = runner.run("fixture", args("overflow"), Duration.ofSeconds(15), () -> false);
        assertTrue(overflow.truncated());
        assertEquals(0, overflow.exitCode());
    }

    @Test
    void timeoutAndCancellationStopDescendants() throws Exception {
        var runner = new ProcessRunner(Map.of("fixture", java), folder);
        for (boolean cancelled : List.of(false, true)) {
            Path pidFile = folder.resolve("child-" + cancelled + ".pid");
            var result = runner.run("fixture", args("tree", pidFile.toString()), Duration.ofSeconds(8),
                () -> cancelled && Files.exists(pidFile));
            assertEquals(cancelled ? ProcessRunner.Outcome.CANCELLED : ProcessRunner.Outcome.TIMED_OUT, result.outcome());
            long pid = Long.parseLong(Files.readString(pidFile));
            assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
        }
    }

    private List<String> args(String... extra) {
        var result = new java.util.ArrayList<>(List.of("-cp", Path.of("target", "test-classes")
            .toAbsolutePath().toString(), ProcessFixture.class.getName()));
        result.addAll(List.of(extra));
        return result;
    }
}
