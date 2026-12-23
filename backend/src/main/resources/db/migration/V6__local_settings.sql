CREATE TABLE local_settings (
    id INTEGER PRIMARY KEY CHECK (id=1),
    quality INTEGER NOT NULL CHECK (quality IN (128,192,256,320)),
    max_concurrent INTEGER NOT NULL CHECK (max_concurrent BETWEEN 1 AND 4),
    destination_path TEXT,
    destination_identity TEXT,
    CHECK ((destination_path IS NULL) = (destination_identity IS NULL))
);
INSERT INTO local_settings(id,quality,max_concurrent) VALUES(1,192,2);
