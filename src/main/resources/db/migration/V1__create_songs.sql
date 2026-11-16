-- Song catalogue. The license is stored as columns on the song row (it's 1:1 with a song),
-- tags go in their own table because a song has many.

CREATE TABLE songs (
    id                      VARCHAR(64)   PRIMARY KEY,
    sort_order              INTEGER       NOT NULL,   -- keeps the catalogue order from songs.json
    title                   VARCHAR(255)  NOT NULL,
    artist                  VARCHAR(255),
    album                   VARCHAR(255),
    genre                   VARCHAR(100),
    duration                INTEGER,                  -- seconds; NULL when unknown
    file                    VARCHAR(255),
    source                  VARCHAR(1024),
    license_type            VARCHAR(100),
    license_credit_required BOOLEAN,
    license_commercial_use  BOOLEAN,
    license_platform_notes  VARCHAR(1024),
    license_attribution     VARCHAR(1024),
    plays                   INTEGER       NOT NULL DEFAULT 0,
    likes                   INTEGER       NOT NULL DEFAULT 0,
    file_there              BOOLEAN       NOT NULL DEFAULT FALSE
);

CREATE TABLE song_tags (
    song_id   VARCHAR(64)  NOT NULL REFERENCES songs (id) ON DELETE CASCADE,
    tag_order INTEGER      NOT NULL,
    tag       VARCHAR(100) NOT NULL,
    PRIMARY KEY (song_id, tag_order)
);
