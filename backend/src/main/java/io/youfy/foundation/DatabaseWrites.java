package io.youfy.foundation;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Component
public final class DatabaseWrites {
    private final ReentrantLock writer = new ReentrantLock(true);
    private final TransactionTemplate transaction;

    DatabaseWrites(PlatformTransactionManager manager) {
        transaction = new TransactionTemplate(manager);
        transaction.setTimeout(5);
    }

    public <T> T inTransaction(Supplier<T> work) {
        writer.lock();
        try {
            return transaction.execute(status -> work.get());
        } finally {
            writer.unlock();
        }
    }
}
