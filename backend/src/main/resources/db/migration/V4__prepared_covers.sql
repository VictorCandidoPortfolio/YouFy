CREATE TABLE prepared_cover (
    id TEXT PRIMARY KEY,
    directory TEXT NOT NULL UNIQUE,
    mime TEXT NOT NULL CHECK (mime IN ('image/png','image/jpeg')),
    width INTEGER NOT NULL,
    height INTEGER NOT NULL,
    original_item_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (width > 0 AND height > 0 AND width * height <= 16000000)
);
CREATE TABLE attempt_cover (
    task_id TEXT PRIMARY KEY REFERENCES conversion_attempt(id),
    cover_id TEXT NOT NULL REFERENCES prepared_cover(id) ON DELETE CASCADE
);
CREATE INDEX attempt_cover_by_asset ON attempt_cover(cover_id);
