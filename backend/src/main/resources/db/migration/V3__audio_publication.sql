CREATE TABLE pending_publication (
    task_id TEXT PRIMARY KEY REFERENCES conversion_attempt(id),
    phase TEXT NOT NULL CHECK (phase IN ('PREPARING','RESERVED','CONFIRMED')),
    staging_directory TEXT NOT NULL,
    staging_identity TEXT NOT NULL,
    candidate_identity TEXT NOT NULL,
    destination_root TEXT NOT NULL,
    destination_identity TEXT NOT NULL,
    final_path TEXT NOT NULL,
    size_bytes INTEGER NOT NULL CHECK (size_bytes > 0),
    content_digest TEXT,
    created_at TEXT NOT NULL,
    confirmed_at TEXT,
    CHECK (phase = 'PREPARING' OR content_digest IS NOT NULL)
);

CREATE TABLE audio_result (
    id TEXT PRIMARY KEY,
    task_id TEXT NOT NULL UNIQUE REFERENCES conversion_attempt(id),
    final_path TEXT NOT NULL,
    created_at TEXT NOT NULL,
    size_bytes INTEGER NOT NULL CHECK (size_bytes > 0),
    file_identity TEXT NOT NULL,
    content_digest TEXT NOT NULL
);

CREATE TABLE native_export_stage (
    id TEXT PRIMARY KEY,
    staging_directory TEXT NOT NULL,
    staging_identity TEXT NOT NULL,
    candidate_identity TEXT NOT NULL
);
