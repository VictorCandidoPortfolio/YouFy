package io.youfy.storage;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

@RestController
class ExportController {
    record Problem(int status, String code, String detail, List<UUID> missingFileIds) {}
    static class ExportFailure extends Exception {
        final Problem problem;
        ExportFailure(int status, String code, String detail, List<UUID> missing) { problem = new Problem(status, code, detail, missing); }
    }

    private final PublicationStore store;
    private final Path temporary;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Semaphore zipSlot = new Semaphore(1);
    private final StorageBudget budget;

    ExportController(PublicationStore store, @Value("${youfy.data-dir}") String data, StorageBudget budget) {
        this.store = store;
        temporary = Path.of(data).resolve("tmp");
        this.budget = budget;
    }

    @GetMapping("/api/v1/files/{id}/download")
    void download(@PathVariable UUID id, HttpServletResponse response) throws IOException, ExportFailure {
        var file = store.find(id);
        if (!available(file)) throw missing(List.of(id), List.of(label(id, file)));
        try (var held = open(file); var input = Files.newInputStream(file.path(), NOFOLLOW_LINKS)) {
            headers(response, "audio/mpeg", file.path().getFileName().toString(), file.size());
            transfer(input, response.getOutputStream(), file.size());
        } catch (StoragePaths.Failure e) { throw missing(List.of(id), List.of(label(id, file))); }
    }

    @PostMapping(path = "/api/v1/exports/zip", consumes = MediaType.APPLICATION_JSON_VALUE)
    void zip(HttpServletRequest request, HttpServletResponse response) throws IOException, ExportFailure {
        var ids = selection(request);
        if (!zipSlot.tryAcquire()) throw new ExportFailure(503, "EXPORT_BUSY", "Uma exportação ZIP já está em andamento.", List.of());
        Path directory = null;
        StorageBudget.Lease lease = null;
        try {
            var missing = new ArrayList<UUID>();
            var namesMissing = new ArrayList<String>();
            var files = new ArrayList<PublicationStore.Result>();
            long size = 0;
            for (var id : ids) {
                var file = store.find(id);
                if (!available(file)) { missing.add(id); namesMissing.add(label(id, file)); }
                else { files.add(file); size = Math.addExact(size, file.size()); }
            }
            if (!missing.isEmpty()) throw missing(missing, namesMissing);
            if (size > StoragePaths.MAX_EXPORT - 2 * 1024 * 1024) throw invalid(413, "A seleção excede o limite do ZIP.");
            lease = budget.reserve(temporary, size + 2 * 1024 * 1024);
            directory = StoragePaths.privateDirectory(temporary, "zip-");
            Path zip = directory.resolve("export.zip");
            var names = new HashSet<String>();
            try (var archive = new ZipOutputStream(Files.newOutputStream(zip, StandardOpenOption.CREATE_NEW))) {
                for (var file : files) {
                    try (var held = open(file); var input = Files.newInputStream(file.path(), NOFOLLOW_LINKS)) {
                        archive.putNextEntry(new ZipEntry(entryName(file.path(), names)));
                        transfer(input, archive, file.size());
                        archive.closeEntry();
                        StoragePaths.requireSpace(temporary, 0);
                    } catch (StoragePaths.Failure e) { throw missing(List.of(file.id()), List.of(label(file.id(), file))); }
                }
            }
            try (var input = Files.newInputStream(zip)) {
                headers(response, "application/zip", "youfy.zip", Files.size(zip));
                input.transferTo(response.getOutputStream());
            }
        } finally {
            try {
                if (directory != null) {
                    Files.deleteIfExists(directory.resolve("export.zip"));
                    Files.deleteIfExists(directory);
                }
            } finally {
                if (lease != null) lease.close();
                zipSlot.release();
            }
        }
    }

    private List<UUID> selection(HttpServletRequest request) throws IOException, ExportFailure {
        byte[] body = request.getInputStream().readNBytes(8193);
        if (body.length > 8192) throw invalid(413, "A seleção excede o limite.");
        try {
            var root = json.readTree(body);
            var input = root.path("fileIds");
            if (!root.isObject() || root.size() != 1 || !input.isArray() || input.isEmpty() || input.size() > 100) {
                throw new IllegalArgumentException();
            }
            var ids = new LinkedHashSet<UUID>();
            for (var node : input) {
                String raw = node.asString();
                UUID id = UUID.fromString(raw);
                if (!raw.equalsIgnoreCase(id.toString()) || !ids.add(id)) throw new IllegalArgumentException();
            }
            return List.copyOf(ids);
        } catch (RuntimeException e) { throw invalid(400, "Informe de 1 a 100 identificadores distintos."); }
    }

    private static boolean available(PublicationStore.Result file) {
        if (file == null) return false;
        try (var held = open(file)) { return true; }
        catch (IOException error) { return false; }
    }

    private static WindowsFileIdentity.HeldPath open(PublicationStore.Result file) throws IOException {
        WindowsFileIdentity.HeldPath held;
        try { held = WindowsFileIdentity.hold(file.path()); }
        catch (IOException error) { throw new StoragePaths.Failure("FILE_MISSING"); }
        try {
            if (held.identity().equals(file.identity()) && Files.isRegularFile(file.path(), NOFOLLOW_LINKS)
                && Files.size(file.path()) == file.size()) return held;
        } catch (IOException ignored) { }
        held.close();
        throw new StoragePaths.Failure("FILE_MISSING");
    }

    static String entryName(Path path, Set<String> taken) {
        String file = path.getFileName().toString();
        String stem = StoragePaths.segment(file.replaceFirst("(?i)\\.mp3$", ""), "audio");
        String name = stem + ".mp3";
        for (int index = 2; !taken.add(name.toLowerCase(Locale.ROOT)); index++) name = stem + " (" + index + ").mp3";
        return name;
    }

    private static void headers(HttpServletResponse response, String type, String filename, long size) {
        response.setContentType(type);
        response.setContentLengthLong(size);
        response.setHeader("Content-Disposition", ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString());
        response.setHeader("X-Content-Type-Options", "nosniff");
    }

    private static void transfer(InputStream input, OutputStream output, long bytes) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        while (bytes > 0) {
            int count = input.read(buffer, 0, (int) Math.min(bytes, buffer.length));
            if (count < 0) throw new StoragePaths.Failure("FILE_MISSING");
            output.write(buffer, 0, count);
            bytes -= count;
        }
    }

    private static String label(UUID id, PublicationStore.Result file) {
        return file == null ? id.toString() : file.path().getFileName().toString();
    }

    private static ExportFailure missing(List<UUID> ids, List<String> names) {
        return new ExportFailure(404, "FILE_MISSING", "Arquivos ausentes: " + String.join(", ", names) + ".", ids);
    }

    private static ExportFailure invalid(int status, String message) {
        return new ExportFailure(status, "INVALID_SELECTION", message, List.of());
    }

    @ExceptionHandler(ExportFailure.class)
    ResponseEntity<Problem> problem(ExportFailure failure) {
        return ResponseEntity.status(failure.problem.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(failure.problem);
    }

    @ExceptionHandler(StoragePaths.Failure.class)
    ResponseEntity<Problem> problem(StoragePaths.Failure failure) {
        return ResponseEntity.status(507).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(
            new Problem(507, failure.getMessage(), "Não foi possível preparar a exportação com segurança.", List.of()));
    }
}
