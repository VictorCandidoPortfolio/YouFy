package io.youfy.storage;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
class PublicationStore {
    record Result(UUID id, Path path, long size, String identity) {}
    private final JdbcTemplate jdbc;

    PublicationStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    void prepare(Publications.Prepared prepared) {
        jdbc.update("""
            INSERT INTO pending_publication(task_id,phase,staging_directory,staging_identity,candidate_identity,
              destination_root,destination_identity,final_path,size_bytes,created_at)
            VALUES (?,'PREPARING',?,?,?,?,?,?,?,?)
            """, prepared.taskId().toString(), prepared.stage().directory().toString(), prepared.stage().directoryIdentity(), prepared.stage().identity(),
            prepared.root().path().toString(), prepared.root().identity(), prepared.target().toString(), prepared.size(),
            Instant.now().toString());
    }

    boolean reserve(Publications.Prepared prepared) {
        return jdbc.update("""
            UPDATE pending_publication SET phase='RESERVED',content_digest=? WHERE task_id=? AND phase='PREPARING'
            AND EXISTS(SELECT 1 FROM conversion_attempt WHERE id=? AND status='PROCESSING' AND cancel_requested=0)
            """, prepared.digest(), prepared.taskId().toString(), prepared.taskId().toString()) == 1;
    }

    List<Publications.Prepared> pending() {
        return jdbc.query("SELECT * FROM pending_publication ORDER BY created_at", (row, index) -> read(row));
    }

    boolean reserved(UUID task) {
        return jdbc.queryForObject("SELECT count(*) FROM pending_publication WHERE task_id=? AND phase<>'PREPARING'", Integer.class, task.toString()) > 0;
    }

    UUID confirm(Publications.Prepared prepared) {
        var id = UUID.randomUUID();
        String now = Instant.now().toString();
        jdbc.update("INSERT INTO audio_result(id,task_id,final_path,created_at,size_bytes,file_identity,content_digest) VALUES(?,?,?,?,?,?,?)",
            id.toString(), prepared.taskId().toString(), prepared.target().toString(), now, prepared.size(), prepared.stage().identity(), prepared.digest());
        jdbc.update("UPDATE pending_publication SET phase='CONFIRMED',confirmed_at=? WHERE task_id=?", now, prepared.taskId().toString());
        return id;
    }

    void remove(UUID task) { jdbc.update("DELETE FROM pending_publication WHERE task_id=?", task.toString()); }

    Result find(UUID id) {
        return jdbc.query("SELECT * FROM audio_result WHERE id=?", (row, index) -> new Result(id,
            Path.of(row.getString("final_path")), row.getLong("size_bytes"), row.getString("file_identity")), id.toString())
            .stream().findFirst().orElse(null);
    }

    private Publications.Prepared read(ResultSet row) throws SQLException {
        var stage = new StoragePaths.Stage(Path.of(row.getString("staging_directory")), row.getString("staging_identity"),
            row.getString("candidate_identity"));
        var root = new StoragePaths.Destination(Path.of(row.getString("destination_root")), row.getString("destination_identity"));
        return new Publications.Prepared(UUID.fromString(row.getString("task_id")), root, stage,
            Path.of(row.getString("final_path")), row.getLong("size_bytes"), row.getString("content_digest"), null);
    }
}
