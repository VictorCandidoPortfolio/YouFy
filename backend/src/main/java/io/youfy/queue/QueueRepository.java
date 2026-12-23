package io.youfy.queue;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.youfy.conversion.ConversionOptions;
import io.youfy.importing.AudioSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
class QueueRepository {
    enum State { PENDING, PROCESSING, COMPLETED, FAILED, CANCELLED }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Task(UUID id, String title, String sourceUrl, String createdAt, UUID retryOfTaskId, long version,
                State status, int progress, UUID fileId, String errorCode, String errorMessage, boolean cancelRequested) {}
    record Attempt(Task task, AudioSource.Item source, ConversionOptions options, String configuration) {}

    private final JdbcTemplate jdbc;
    QueueRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    Attempt create(AudioSource.Item source, ConversionOptions options, String configuration, UUID retryOf) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO conversion_attempt
            (id,video_id,source_url,title,quality,start_ms,end_ms,duration_ms,audio_bitrate,configuration,status,progress,version,created_at,retry_of)
            VALUES (?,?,?,?,?,?,?,?,?,?,'PENDING',0,1,?,?)
            """, id.toString(), source.videoId(), "https://www.youtube.com/watch?v=" + source.videoId(), source.title(),
            options.quality(), options.startMs(), options.endMs(), options.sourceDurationMs(), source.audioBitrate(),
            configuration, now(), retryOf == null ? null : retryOf.toString());
        return get(id);
    }

    Attempt get(UUID id) {
        return jdbc.query("SELECT * FROM conversion_attempt WHERE id=?", (row, n) -> read(row), id.toString())
            .stream().findFirst().orElse(null);
    }

    List<Task> snapshot() {
        return jdbc.query("SELECT * FROM conversion_attempt ORDER BY created_at,id", (row, n) -> read(row).task());
    }

    Attempt claim() {
        var ids = jdbc.query("SELECT id FROM conversion_attempt WHERE status='PENDING' ORDER BY created_at,id LIMIT 1",
            (row, n) -> UUID.fromString(row.getString(1)));
        if (ids.isEmpty()) return null;
        UUID id = ids.getFirst();
        int count = jdbc.update("""
            UPDATE conversion_attempt SET status='PROCESSING',started_at=?,version=version+1
            WHERE id=? AND status='PENDING'
            """, now(), id.toString());
        return count == 1 ? get(id) : null;
    }

    int activeCount() {
        return jdbc.queryForObject("SELECT count(*) FROM conversion_attempt WHERE status IN ('PENDING','PROCESSING')", Integer.class);
    }

    boolean retried(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM conversion_attempt WHERE retry_of=?", Integer.class, id.toString()) > 0;
    }

    Task cancel(Attempt attempt) {
        Task task = attempt.task();
        if (task.status() == State.PENDING) return finish(attempt, State.CANCELLED, null);
        if (!task.cancelRequested()) jdbc.update("""
            UPDATE conversion_attempt SET cancel_requested=1,version=version+1 WHERE id=? AND status='PROCESSING'
            """, task.id().toString());
        return get(task.id()).task();
    }

    Task finish(Attempt attempt, State state, String error) {
        return finish(attempt, state, error, null);
    }

    Task finish(Attempt attempt, State state, String error, UUID fileId) {
        Task task = attempt.task();
        int updated = jdbc.update("""
            UPDATE conversion_attempt SET status=?,finished_at=?,progress=?,error_code=?,file_id=?,version=version+1
            WHERE id=? AND status=? AND version=?
            """, state.name(), now(), state == State.COMPLETED ? 100 : task.progress(), error,
            fileId == null ? null : fileId.toString(), task.id().toString(), task.status().name(), task.version());
        if (updated != 1) throw new IllegalStateException("Task state changed before finalization");
        return get(task.id()).task();
    }

    Task progress(UUID id, int value) {
        int count = jdbc.update("""
            UPDATE conversion_attempt SET progress=?,version=version+1
            WHERE id=? AND status='PROCESSING' AND cancel_requested=0 AND progress<?
            """, value, id.toString(), value);
        return count == 0 ? null : get(id).task();
    }

    void recover() {
        jdbc.update("""
            UPDATE conversion_attempt SET status=CASE WHEN cancel_requested=1 THEN 'CANCELLED' ELSE 'FAILED' END,
              error_code=CASE WHEN cancel_requested=1 THEN NULL ELSE 'INTERRUPTED' END,
              finished_at=?,version=version+1 WHERE status='PROCESSING'
            """, now());
    }

    private static Attempt read(ResultSet row) throws SQLException {
        var source = new AudioSource.Item(row.getString("video_id"), nullableLong(row, "duration_ms"),
            row.getObject("audio_bitrate") == null ? null : row.getDouble("audio_bitrate"), row.getString("title"));
        var options = new ConversionOptions(row.getInt("quality"), nullableLong(row, "start_ms"), nullableLong(row, "end_ms"), source.durationMs());
        String error = row.getString("error_code");
        String message = error == null ? null : switch (error) {
            case "INTERRUPTED" -> "A conversão foi interrompida. Tente novamente.";
            case "OUTPUT_COLLISION" -> "Já existe um arquivo com esse nome na pasta escolhida.";
            case "DESTINATION_REQUIRED", "DESTINATION_UNAVAILABLE", "UNSAFE_PATH" -> "Escolha novamente uma pasta de destino válida.";
            case "DESTINATION_NOT_WRITABLE" -> "A pasta de destino não permite gravação.";
            case "DESTINATION_VOLUME_UNSUPPORTED" -> "O volume não é compatível com a publicação segura.";
            case "TEMPORARY_PROTECTION_FAILED" -> "Não foi possível proteger os arquivos temporários.";
            case "INSUFFICIENT_STORAGE" -> "Espaço disponível insuficiente.";
            case "COVER_UNAVAILABLE" -> "A capa preparada está indisponível.";
            default -> "Não foi possível converter o áudio.";
        };
        var task = new Task(UUID.fromString(row.getString("id")), source.title(), row.getString("source_url"),
            row.getString("created_at"), uuid(row.getString("retry_of")), row.getLong("version"),
            State.valueOf(row.getString("status")), row.getInt("progress"), uuid(row.getString("file_id")),
            error, message, row.getBoolean("cancel_requested"));
        return new Attempt(task, source, options, row.getString("configuration"));
    }

    private static String now() { return Instant.now().toString(); }
    private static UUID uuid(String value) { return value == null ? null : UUID.fromString(value); }
    private static Long nullableLong(ResultSet row, String column) throws SQLException {
        long value = row.getLong(column);
        return row.wasNull() ? null : value;
    }
}
