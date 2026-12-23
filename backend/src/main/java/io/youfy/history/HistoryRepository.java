package io.youfy.history;

import java.util.*;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class HistoryRepository {
    record Row(UUID task, String source, String title, String created, int quality, String configuration, String status,
               UUID file, String path, long size, String identity) {}
    record Page(List<Row> rows, long total) {}
    private final NamedParameterJdbcTemplate jdbc;

    HistoryRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    Page search(History.Filter filter) {
        var conditions = new ArrayList<String>();
        conditions.add("history_visible=1");
        var bindings = new MapSqlParameterSource().addValue("size", filter.size()).addValue("offset", filter.offset());
        if (!filter.query().isEmpty()) {
            conditions.add("""
                (instr(youfy_casefold(coalesce(title,'')),youfy_casefold(:q))>0
                OR instr(youfy_casefold(coalesce(json_extract(configuration,'$.metadata.title'),'')),youfy_casefold(:q))>0
                OR instr(youfy_casefold(source_url),youfy_casefold(:q))>0)
                """);
            bindings.addValue("q", filter.query());
        }
        if (filter.status() != null) {
            conditions.add("status=:status");
            bindings.addValue("status", filter.status());
        }
        if (filter.from() != null) {
            conditions.add("history_date_key>=:from");
            bindings.addValue("from", filter.from());
        }
        if (filter.to() != null) {
            conditions.add("history_date_key<=:to");
            bindings.addValue("to", filter.to());
        }
        String where = String.join(" AND ", conditions);
        // Count and page are evaluated in the same SQLite read snapshot, even for an empty page.
        return jdbc.query("""
            WITH selected AS (
                SELECT id, history_date_key FROM conversion_attempt WHERE %s
                ORDER BY history_date_key DESC, id DESC LIMIT :size OFFSET :offset
            ), tally AS (SELECT count(*) total FROM conversion_attempt WHERE %s)
            SELECT tally.total, attempt.*, result.id AS result_id, result.final_path, result.size_bytes, result.file_identity
            FROM tally LEFT JOIN selected ON 1=1
            LEFT JOIN conversion_attempt attempt ON attempt.id=selected.id
            LEFT JOIN audio_result result ON result.task_id=attempt.id
            ORDER BY selected.history_date_key DESC, selected.id DESC
            """.formatted(where, where), bindings, result -> {
            var rows = new ArrayList<Row>();
            long total = 0;
            while (result.next()) {
                total = result.getLong("total");
                String id = result.getString("id");
                if (id == null) continue;
                String file = result.getString("result_id");
                rows.add(new Row(UUID.fromString(id), result.getString("source_url"), result.getString("title"),
                    result.getString("created_at"), result.getInt("quality"), result.getString("configuration"), result.getString("status"),
                    file == null ? null : UUID.fromString(file), result.getString("final_path"), result.getLong("size_bytes"),
                    result.getString("file_identity")));
            }
            return new Page(List.copyOf(rows), total);
        });
    }

    boolean hide(UUID id) {
        return jdbc.update("UPDATE conversion_attempt SET history_visible=0 WHERE id=:id", Map.of("id", id.toString())) == 1;
    }

    Set<String> completed(Collection<String> ids) {
        if (ids.isEmpty()) return Set.of();
        return new HashSet<>(jdbc.queryForList("""
            SELECT DISTINCT video_id FROM conversion_attempt
            WHERE video_id IN (:ids) AND status='COMPLETED' AND history_visible=1
            """, Map.of("ids", ids), String.class));
    }
}
