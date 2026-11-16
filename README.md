# Beatbound

Spring Boot port of the Node `music-streaming-backend`. Serves song metadata and streams MP3s
either from local disk (HTTP Range) or via presigned S3 URLs.

## Run

Song metadata lives in PostgreSQL. Start it first:

```bash
docker compose up -d                    # Postgres on localhost:5432 (db/user/password: beatbound)
DB_PORT=55432 docker compose up -d      # ...or another host port if 5432 is taken (then set DB_URL to match)
```

On startup Flyway creates the tables (`src/main/resources/db/migration`), and if the `songs` table is
empty, `SongDataLoader` seeds it from `src/main/resources/data/songs.json`. Restarts don't re-seed.
To reload from the JSON, empty the table (or `docker compose down -v` to delete the DB) and restart.

```bash
# local files from ./songs
USE_LOCAL=true ./mvnw spring-boot:run

# S3 presigned URLs (credentials from the AWS default chain: env vars, ~/.aws, IAM role)
S3_BUCKET=my-bucket AWS_REGION=ap-south-1 ./mvnw spring-boot:run
```

Tests: `./mvnw verify` (uses in-memory H2, no Postgres needed).
Docker: `docker build -t beatbound . && docker run -p 5001:5001 -e USE_LOCAL=true -e DB_URL=jdbc:postgresql://host.docker.internal:5432/beatbound beatbound`

## Endpoints

| Method | Path | Description |
|---|---|---|
| GET | `/` | `API is working ✅` |
| GET | `/api/music/songs` | `{ success, count, data }` |
| GET | `/api/music/songs/{id}` | `{ success, data }` or 404 |
| GET | `/api/music/stream/{id}` | Local: MP3 bytes (200 / 206 with Range / 416). S3: `{ url }` |
| GET | `/metrics` | Prometheus metrics |
| GET | `/metrics/summary` | p95 / p99 latency bucket ranges for the stream route |
| GET | `/health` | Health check |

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

## Database schema

PostgreSQL, managed by Flyway migrations in `src/main/resources/db/migration`
(`V1__create_songs.sql`, `V2__flatten_license.sql`).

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
├── model/                    Song entity (also the JSON shape)
├── dto/                      ApiResponse envelope { success, count, data, error }
├── exception/                SongNotFoundException, GlobalExceptionHandler
└── config/                   properties, CORS, request logging, S3 client
```

Request flow: `controller → service → repository → database`. Tests mirror the same packages.
