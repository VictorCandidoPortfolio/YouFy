package io.youfy.storage;

import org.springframework.stereotype.Component;
import java.io.IOException;
import java.nio.file.Path;

@Component
public class StorageBudget {
    private static final long LIMIT = 4L * 1024 * 1024 * 1024;
    private long reserved;

    public synchronized Lease reserve(Path directory, long bytes) throws IOException {
        if (bytes < 0 || bytes > LIMIT - reserved) throw new StoragePaths.Failure("INSUFFICIENT_STORAGE");
        StoragePaths.requireSpace(directory, bytes);
        reserved += bytes;
        return new Lease(bytes);
    }

    public final class Lease implements AutoCloseable {
        private long bytes;
        private Lease(long bytes) { this.bytes = bytes; }
        public void grow(long target) throws IOException {
            synchronized (StorageBudget.this) {
                if (target <= bytes) return;
                if (target - bytes > LIMIT - reserved) throw new StoragePaths.Failure("INSUFFICIENT_STORAGE");
                reserved += target - bytes;
                bytes = target;
            }
        }
        @Override public void close() {
            synchronized (StorageBudget.this) {
                reserved -= bytes;
                bytes = 0;
            }
        }
    }
}
