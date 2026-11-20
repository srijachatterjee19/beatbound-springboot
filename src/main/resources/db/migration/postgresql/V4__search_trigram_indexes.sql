-- Search is "title/artist/album ILIKE '%term%'". A normal B-tree index can't help with a leading
-- wildcard, so without these Postgres scans every row. pg_trgm splits text into 3-letter chunks
-- ("dre", "rea", "eam", ...) and a GIN index maps each chunk to the rows containing it, so a
-- substring search only looks at rows that contain all of the term's chunks.
--
-- Postgres-only: this file lives in db/migration/postgresql, so the H2 test database skips it.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_songs_title_trgm  ON songs USING gin (title gin_trgm_ops);
CREATE INDEX idx_songs_artist_trgm ON songs USING gin (artist gin_trgm_ops);
CREATE INDEX idx_songs_album_trgm  ON songs USING gin (album gin_trgm_ops);
