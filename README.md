# Beatbound

Spring Boot port of the Node `music-streaming-backend`. Serves song metadata and streams MP3s
either from local disk (HTTP Range) or via presigned S3 URLs.

## Run

Song metadata lives in PostgreSQL, with Redis as a cache in front of it. Start both first:

```bash
docker compose up -d                    # Postgres on :5432 (db/user/password: beatbound), Redis on :6379
DB_PORT=55432 docker compose up -d      # ...or another host port if 5432 is taken (then set DB_URL to match)
```

Redis is optional: if it's down, requests are served from Postgres (a warning is logged per request).

On startup Flyway creates the tables (`src/main/resources/db/migration`), and if the `songs` table is
empty, `SongDataLoader` seeds it from `src/main/resources/data/songs.json`. Restarts don't re-seed.
To reload from the JSON, empty the table (or `docker compose down -v` to delete the DB) and restart.

```bash
# local files from ./songs
USE_LOCAL=true ./mvnw spring-boot:run

# S3 presigned URLs (credentials from the AWS default chain: env vars, ~/.aws, IAM role)
S3_BUCKET=my-bucket AWS_REGION=ap-south-1 ./mvnw spring-boot:run
```

Tests: `./mvnw verify` (uses in-memory H2 and an in-memory cache, no Postgres or Redis needed).

### Testing at scale (1M songs)

```bash
# after the app has started once (tables exist), add ~1M synthetic songs (~3 min)
docker compose exec -T postgres psql -U beatbound -v n=1000000 < scripts/seed-bulk.sql
docker compose exec redis redis-cli FLUSHALL           # drop cached pages from before the seed

# load test: MODE=search | song | pages | deep | cursor; CACHE_TYPE=none on the server to compare without Redis
MODE=search VUS=20 DUR=20s k6 run scripts/k6-catalog.js

# offset vs keyset on random pages across the whole catalogue (mostly cache misses)
MODE=deep   VUS=20 DUR=15s k6 run scripts/k6-catalog.js   # ?page=N   (OFFSET)
MODE=cursor VUS=20 DUR=15s k6 run scripts/k6-catalog.js   # ?cursor=N (keyset)
```

Docker: `docker build -t beatbound . && docker run -p 5001:5001 -e USE_LOCAL=true -e DB_URL=jdbc:postgresql://host.docker.internal:5432/beatbound beatbound`

## Endpoints

| Method | Path | Description |
|---|---|---|
| GET | `/` | `API is working ✅` |
| GET | `/api/music/songs?page=0&size=20` | One page in catalogue order: `{ success, count, data, page, size, hasNext, nextCursor }`. `size` 1-100 |
| GET | `/api/music/songs?cursor=…&size=20` | Keyset paging: the page after `cursor` (a `nextCursor` from the previous page). Same shape without `page`; the same cost on any page |
| GET | `/api/music/songs/search?q=dream&page=0&size=20` | Title/artist/album contains `q` (case-insensitive, 3-100 chars), same shape. Also takes `cursor` instead of `page` |
| GET | `/api/music/songs/{id}` | `{ success, data }` or 404 |
| GET | `/api/music/stream/{id}` | Local: MP3 bytes (200 / 206 with Range / 416). S3: `{ url }` |
| GET | `/metrics` | Prometheus metrics |
| GET | `/metrics/summary` | p95 / p99 latency bucket ranges for the stream route |
| GET | `/health` | Health check |

**Paging:** start with no `page`/`cursor`, then pass each response's `nextCursor` as `cursor` until `hasNext` is
false (`nextCursor` is then absent). `page` still works for jumping to a page number, but `OFFSET` gets slower
the deeper the page. Sending both `page` and `cursor`, or a malformed cursor, returns 400. Treat the cursor as
an opaque string.

## Configuration (env vars)

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `5001` | HTTP port |
| `USE_LOCAL` | `false` | `true` = stream from disk, `false` = presigned S3 URL |
| `SONGS_DIR` | `songs` | Folder with `{id}.mp3` files (local mode) |
| `S3_BUCKET` | — | Required in S3 mode |
| `AWS_REGION` | `us-east-1` | S3 region |
| `DB_URL` | `jdbc:postgresql://localhost:5432/beatbound` | JDBC URL |
| `DB_USER` / `DB_PASSWORD` | `beatbound` / `beatbound` | DB credentials |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis cache |
| `CACHE_TYPE` | `redis` | `none` turns caching off |

## Database schema

PostgreSQL, managed by Flyway migrations in `src/main/resources/db/migration`:

- `common/` (every database): `V1__create_songs.sql`, `V2__flatten_license.sql`, `V3__index_sort_order.sql`, `V5__unique_sort_order.sql` (makes that index unique, which keyset paging relies on)
- `postgresql/` (Postgres only, skipped by the H2 tests): `V4__search_trigram_indexes.sql` (`pg_trgm` GIN indexes on title, artist, album)

```
┌──────────────────────────────┐          ┌──────────────────────────────┐
│ songs                        │          │ song_tags                    │
├──────────────────────────────┤          ├──────────────────────────────┤
│ PK id          VARCHAR(64)   │◀────────┐│ PK,FK song_id   VARCHAR(64)  │
│    sort_order  INTEGER  NN   │  1    * └┤ PK    tag_order INTEGER      │
│    title       VARCHAR  NN   │          │       tag       VARCHAR(100) │
│    artist      VARCHAR       │          └──────────────────────────────┘
│    album       VARCHAR       │
│    genre       VARCHAR       │          One song has many tags.
│    duration    INTEGER       │          Deleting a song deletes its tags
│    file        VARCHAR       │          (ON DELETE CASCADE).
│    source      VARCHAR(1024) │
│    license     VARCHAR(100)  │
│    plays       INTEGER  NN   │
│    likes       INTEGER  NN   │
│    file_there  BOOLEAN  NN   │
└──────────────────────────────┘
NN = NOT NULL
```

| Constraint | Table | Enforces |
|---|---|---|
| `songs_pkey` | songs | `id` is unique |
| `idx_songs_sort_order` | songs | unique index: `sort_order` is unique; fast `ORDER BY sort_order LIMIT n` and `WHERE sort_order > :cursor` for paging |
| `idx_songs_{title,artist,album}_trgm` | songs | GIN trigram indexes: fast `ILIKE '%term%'` search |
| `song_tags_pkey` | song_tags | `(song_id, tag_order)` is unique: one tag per position per song |
| `song_tags_song_id_fkey` | song_tags | every tag belongs to an existing song; deleting a song deletes its tags |

`sort_order` keeps the order of `songs.json`; `tag_order` keeps each song's tag order.
Flyway also creates `flyway_schema_history` to track which migrations have run.

## Layout

```
com.beatbound
├── BeatboundApplication      entry point
├── controller/               HTTP endpoints: Home, Song, Stream, MetricsSummary
├── service/                  SongService, SongDataLoader (seeds DB from songs.json),
│                             StreamingStrategy + Local / S3 implementations
├── repository/               SongRepository (Spring Data JPA)
├── model/                    Song entity
├── dto/                      ApiResponse envelope, SongDto (JSON shape + cached value), SongPage
├── exception/                SongNotFoundException, InvalidRequestException, GlobalExceptionHandler
└── config/                   properties, CORS, request logging, S3 client, Redis cache
scripts/                      seed-bulk.sql (1M synthetic songs), k6-catalog.js (load test)
```

Request flow: `controller → service → repository → database`. Tests mirror the same packages.
