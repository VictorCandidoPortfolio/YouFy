package io.youfy.foundation;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/** For trusted adapters that construct discrete arguments from validated domain values. */
public final class ProcessRunner {
    private static final int OUTPUT_LIMIT = 128 * 1024;
    private final Map<String, Path> executables;
    private final Path directory;
    private final int outputLimit;

    public enum Outcome { EXITED, TIMED_OUT, CANCELLED }
    public record Result(Outcome outcome, Integer exitCode, String stdout, String stderr, boolean truncated) {
        public JsonNode jsonOutput() {
            if (truncated) throw new IllegalStateException("Saída incompleta do processo.");
            return JsonMapper.builder().build().readTree(stdout);
        }
    }

    public ProcessRunner(Map<String, Path> executables, Path directory) {
        this(executables, directory, OUTPUT_LIMIT);
    }

    public ProcessRunner(Map<String, Path> executables, Path directory, int outputLimit) {
        if (outputLimit < 1 || outputLimit > 2 * 1024 * 1024) throw new IllegalArgumentException("Limite de saída inválido.");
        this.outputLimit = outputLimit;
        this.executables = Map.copyOf(executables);
        this.directory = directory.toAbsolutePath().normalize();
        for (Path executable : this.executables.values()) {
            if (!executable.isAbsolute() || !Files.isRegularFile(executable) ||
                (com.sun.jna.Platform.isWindows() && !executable.toString().toLowerCase(Locale.ROOT).endsWith(".exe"))) {
                throw new IllegalArgumentException("Executável aprovado inválido.");
            }
        }
    }

    public Result run(String tool, List<String> arguments, Duration timeout, BooleanSupplier cancelled)
        throws IOException, InterruptedException {
        Path executable = executables.get(tool);
        if (executable == null || arguments.size() > 128 || timeout.isNegative() || timeout.isZero() ||
            timeout.compareTo(Duration.ofMinutes(30)) > 0) {
            throw new IllegalArgumentException("Parâmetros de execução inválidos.");
        }
        ArrayList<String> command = new ArrayList<>();
        command.add(executable.toString());
        for (String argument : arguments) {
            if (argument == null || argument.length() > 8192 || argument.indexOf(0) >= 0 ||
                argument.contains("\n") || argument.contains("\r")) {
                throw new IllegalArgumentException("Argumento inválido.");
            }
            command.add(argument);
        }
        if (cancelled.getAsBoolean()) return new Result(Outcome.CANCELLED, null, "", "", false);

        var builder = new ProcessBuilder(command).directory(directory.toFile());
        builder.environment().clear();
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null) builder.environment().put("SystemRoot", systemRoot);
        builder.environment().put("TMP", directory.toString());
        builder.environment().put("TEMP", directory.toString());
        builder.environment().put("TMPDIR", directory.toString());

        var process = builder.start();
        Set<ProcessHandle> descendants = new HashSet<>();
        var readers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            process.getOutputStream().close();
            var stdout = readers.submit(() -> capture(process.getInputStream()));
            var stderr = readers.submit(() -> capture(process.getErrorStream()));
            long deadline = System.nanoTime() + timeout.toNanos();
            Outcome reason = Outcome.EXITED;
            do {
                process.descendants().forEach(descendants::add);
                if (cancelled.getAsBoolean()) {
                    reason = Outcome.CANCELLED;
                    break;
                }
                if (System.nanoTime() - deadline >= 0) {
                    reason = Outcome.TIMED_OUT;
                    break;
                }
            } while (!process.waitFor(40, TimeUnit.MILLISECONDS));

            if (reason != Outcome.EXITED || !descendants.isEmpty()) terminate(process, descendants);
            var output = stdout.get(3, TimeUnit.SECONDS);
            var errors = stderr.get(3, TimeUnit.SECONDS);
            return new Result(reason, reason == Outcome.EXITED ? process.exitValue() : null,
                output.text(), errors.text(), output.truncated() || errors.truncated());
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("Não foi possível ler a saída do processo.", e);
        } finally {
            try {
                if (process.isAlive() || descendants.stream().anyMatch(ProcessHandle::isAlive)) {
                    terminate(process, descendants);
                }
            } finally {
                readers.shutdownNow();
            }
        }
    }

    private static void terminate(Process process, Set<ProcessHandle> descendants) throws InterruptedException {
        process.descendants().forEach(descendants::add);
        process.destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (process.isAlive() || descendants.stream().anyMatch(ProcessHandle::isAlive)) {
            if (System.nanoTime() - deadline >= 0) throw new IllegalStateException("O processo não encerrou.");
            Thread.sleep(20);
        }
    }

    private record Captured(String text, boolean truncated) {}

    private Captured capture(InputStream stream) throws IOException {
        try (stream; var bytes = new ByteArrayOutputStream()) {
            boolean truncated = false;
            byte[] buffer = new byte[4096];
            for (int count; (count = stream.read(buffer)) != -1;) {
                int accepted = Math.min(count, outputLimit - bytes.size());
                bytes.write(buffer, 0, accepted);
                truncated |= accepted < count;
            }
            return new Captured(bytes.toString(StandardCharsets.UTF_8), truncated);
        }
    }
}
