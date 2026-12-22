package io.youfy.foundation;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static java.nio.file.StandardOpenOption.*;

public final class DataArea implements AutoCloseable {
    private final Path root;
    private final FileChannel channel;
    private final FileLock lock;

    public DataArea(Path requested) throws IOException {
        if (!requested.isAbsolute()) throw new IOException("O diretório de dados deve ser absoluto.");
        root = requested.normalize();
        createDirectories(root);
        channel = FileChannel.open(root.resolve("backend.lock"), CREATE, WRITE);
        try {
            lock = channel.tryLock();
            if (lock == null) throw new IOException("A área de dados já está em uso.");
        } catch (IOException | OverlappingFileLockException e) {
            channel.close();
            throw new IOException("Não foi possível obter o lock da área de dados.", e);
        }
    }

    static void createDirectories(Path root) throws IOException {
        Files.createDirectories(root);
        for (String directory : List.of("db", "config", "logs", "tmp", "covers")) {
            Files.createDirectories(root.resolve(directory));
        }
    }

    Path database() {
        return root.resolve("db").resolve("youfy.sqlite");
    }

    @Override
    public void close() throws IOException {
        try {
            lock.release();
        } finally {
            channel.close();
        }
    }
}
