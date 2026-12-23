ALTER TABLE conversion_attempt ADD COLUMN history_visible INTEGER NOT NULL DEFAULT 1 CHECK (history_visible IN (0,1));
ALTER TABLE conversion_attempt ADD COLUMN history_date_key TEXT GENERATED ALWAYS AS (
    substr(created_at,1,19) || '.' ||
    substr(CASE WHEN length(created_at)>20 THEN substr(created_at,21,length(created_at)-21) ELSE '' END || '000000000',1,9)
) VIRTUAL;
CREATE INDEX conversion_history_date ON conversion_attempt(history_visible, history_date_key DESC, id DESC);
CREATE INDEX conversion_history_status ON conversion_attempt(history_visible, status, history_date_key DESC, id DESC);
CREATE INDEX conversion_history_source ON conversion_attempt(video_id, status, history_visible);
