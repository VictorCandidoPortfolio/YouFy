CREATE TABLE conversion_attempt (
    id TEXT PRIMARY KEY,
    video_id TEXT NOT NULL,
    source_url TEXT NOT NULL,
    title TEXT,
    quality INTEGER NOT NULL CHECK (quality IN (128,192,256,320)),
    start_ms INTEGER,
    end_ms INTEGER,
    duration_ms INTEGER,
    audio_bitrate REAL,
    configuration TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('PENDING','PROCESSING','COMPLETED','FAILED','CANCELLED')),
    progress INTEGER NOT NULL CHECK (progress BETWEEN 0 AND 100),
    version INTEGER NOT NULL CHECK (version >= 1),
    cancel_requested INTEGER NOT NULL DEFAULT 0 CHECK (cancel_requested IN (0,1)),
    created_at TEXT NOT NULL,
    started_at TEXT,
    finished_at TEXT,
    retry_of TEXT UNIQUE REFERENCES conversion_attempt(id),
    file_id TEXT,
    error_code TEXT,
    CHECK ((start_ms IS NULL AND end_ms IS NULL) OR
        (start_ms IS NOT NULL AND end_ms IS NOT NULL AND duration_ms IS NOT NULL
         AND start_ms >= 0 AND end_ms > start_ms AND end_ms <= duration_ms))
);
CREATE INDEX conversion_attempt_pending ON conversion_attempt(status, created_at, id);
