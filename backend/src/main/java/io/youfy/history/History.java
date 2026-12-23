package io.youfy.history;

import io.youfy.foundation.DatabaseWrites;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class History {
    private final HistoryRepository repository;
    private final DatabaseWrites writes;

    History(HistoryRepository repository, DatabaseWrites writes) { this.repository = repository; this.writes = writes; }

    record Filter(String query, String status, String from, String to, int size, long offset) {}

    HistoryRepository.Page search(Filter filter) { return repository.search(filter); }

    boolean hide(UUID id) { return writes.inTransaction(() -> repository.hide(id)); }

    public Set<String> previouslyConverted(Collection<String> ids) {
        return repository.completed(ids);
    }
}
