-- Adds synthetic songs on top of the 20 real ones, to test pagination, search and caching at scale.
-- Start the app once first (so Flyway creates the tables and seeds the 20 songs), then:
--
--   docker compose exec -T postgres psql -U beatbound -v n=1000000 < scripts/seed-bulk.sql
--
-- Re-running replaces the synthetic songs (ids 'gen-...'); the 20 real songs are never touched.
-- Afterwards, flush the cache so no stale pages are served: docker compose exec redis redis-cli FLUSHALL

\if :{?n}
\else
  \set n 1000000
\endif

\timing on

DELETE FROM songs WHERE id LIKE 'gen-%';   -- tags go too (ON DELETE CASCADE)

SELECT setseed(0.42);  -- same "random" catalogue every run

-- Titles/artists/albums are built from word lists so search terms hit realistic numbers of rows:
-- a common word ("love") matches tens of thousands of songs, a rare artist name only a few.
WITH words AS (
    SELECT
        ARRAY['love','night','dream','fire','summer','heart','rain','shadow','gold','river',
              'electric','midnight','broken','wild','silver','ocean','neon','paper','stone','velvet',
              'echo','city','moon','ghost','sugar','storm','crystal','highway','honey','thunder'] AS t,
        ARRAY['the','blue','lost','young','black','red','happy','golden','lonely','cosmic',
              'royal','sonic','urban','quiet','lucky'] AS a1,
        ARRAY['wolves','kings','riders','sisters','machines','foxes','pilots','saints','tigers','owls',
              'dreamers','strangers','satellites','lovers','giants','monks','sailors','ravens'] AS a2,
        ARRAY['Electronic','Pop','Rock','Jazz','Hip-Hop','Classical','Ambient','Folk','Funk','Metal'] AS g,
        ARRAY['CC BY','CC BY-SA','CC BY-NC','CC BY-NC-ND','CC0'] AS l
)
INSERT INTO songs (id, sort_order, title, artist, album, genre, duration, file, license, plays, likes, file_there)
SELECT
    'gen-' || i,
    1000 + i,
    initcap(t[1 + floor(random() * 30)::int] || ' ' || t[1 + floor(random() * 30)::int])
        || CASE WHEN random() < 0.3 THEN ' ' || (1 + floor(random() * 9)::int) ELSE '' END,
    initcap(a1[1 + floor(random() * 15)::int] || ' ' || a2[1 + floor(random() * 18)::int])
        || ' ' || (1 + floor(random() * 500)::int),        -- ~135k distinct artists
    initcap(t[1 + floor(random() * 30)::int] || ' ' || a2[1 + floor(random() * 18)::int]),
    g[1 + floor(random() * 10)::int],
    60 + floor(random() * 360)::int,
    'gen-' || i || '.mp3',
    l[1 + floor(random() * 5)::int],
    floor(random() * 100000)::int,
    floor(random() * 5000)::int,
    false
FROM words, generate_series(1, :n) AS i;

-- Two tags per song: its genre, plus a mood
INSERT INTO song_tags (song_id, tag_order, tag)
SELECT id, 0, lower(genre) FROM songs WHERE id LIKE 'gen-%';

INSERT INTO song_tags (song_id, tag_order, tag)
SELECT id, 1, (ARRAY['chill','upbeat','dark','happy','sad','energetic','calm','romantic'])[1 + floor(random() * 8)::int]
FROM songs WHERE id LIKE 'gen-%';

-- Refresh planner statistics so Postgres knows the table is now large
ANALYZE songs;
ANALYZE song_tags;

SELECT count(*) AS songs FROM songs;
