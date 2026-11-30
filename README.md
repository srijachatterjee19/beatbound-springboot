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

### Observability (Prometheus + Grafana, local)

Prometheus and Grafana run as an opt-in Compose profile, so a plain `docker compose up` doesn't start them:

```bash
docker compose --profile observability up -d prometheus grafana
```

- **Grafana:** http://localhost:3000 opens the **Beatbound** dashboard without logging in (read-only). Log in as `admin` / `admin` (or `GRAFANA_ADMIN_PASSWORD`) to edit it.
- **Prometheus:** http://localhost:9090. It scrapes `/metrics` on the host's port 5001 every 5s, so it works whether the backend runs with `./mvnw` or in Compose.
- Both ports are bound to `127.0.0.1`. These are local tools, not part of the EC2 deployment.

The dashboard (`observability/grafana/dashboards/beatbound.json`) has these panels:

| Row | Panels |
|---|---|
| HTTP | requests/s, p95 and p99 latency per route; 4xx/5xx errors per route and status |
| Pagination | requests/s and p50/p95 latency for offset (`?page=N`) vs keyset (`?cursor=N`) |
| Server | Tomcat busy vs max worker threads, JVM threads, server and machine CPU, Hikari pool (active, idle, waiting) and connection wait time |
| Redis cache | hit ratio and hits/misses per cache (empty with `CACHE_TYPE=none`) |
| k6 | client-side requests/s, VUs and latency, when k6 sends its metrics to Prometheus |

Offset and keyset requests share the route `/api/music/songs`, so the app adds a `paging` tag
(`offset`, `cursor` or `none`) to `http_server_requests_seconds` (`PagingObservationConvention`). The
server-side percentiles are estimated from the histogram buckets in `application.yml` (5ms to 5s), so
they're approximate.

To show k6's own numbers next to the server's, send them to Prometheus:

```bash
export K6_PROMETHEUS_RW_SERVER_URL=http://localhost:9090/api/v1/write
export K6_PROMETHEUS_RW_TREND_AS_NATIVE_HISTOGRAM=true                  # percentiles that combine correctly
export K6_SYSTEM_TAGS=status,method,name,scenario,expected_response     # no per-URL series
MODE=deep   VUS=10 DUR=15s k6 run -o experimental-prometheus-rw scripts/k6-catalog.js
MODE=cursor VUS=10 DUR=15s k6 run -o experimental-prometheus-rw scripts/k6-catalog.js
```

k6 pushes its metrics every few seconds, so its requests/s panel is approximate. The server-side
requests/s panel counts every request. Prometheus and Grafana also use CPU on the same machine, so
leave them stopped for runs whose numbers you want to compare with the results below.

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

## Streaming from S3

In S3 mode the backend never sends audio. `GET /api/music/stream/{id}` returns `{ "url": "<presigned link>" }`
for the object `{id}.mp3`, and the browser plays the MP3 straight from S3, which handles Range requests (seeking)
itself. Signing a link happens locally: the backend makes no call to S3.

```
browser ──GET /api/music/stream/1──▶ backend ──▶ { url } (signed, valid 1h, reused for 59m)
browser ──GET <url>, Range: bytes=…──▶ S3 ──▶ 206 audio/mpeg
```

### Setup

1. **IAM:** create a policy that only covers the bucket and attach it to the user whose access key the app uses:
   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       { "Effect": "Allow", "Action": ["s3:CreateBucket", "s3:ListBucket", "s3:GetBucketLocation"],
         "Resource": "arn:aws:s3:::my-bucket" },
       { "Effect": "Allow", "Action": ["s3:GetObject", "s3:PutObject"],
         "Resource": "arn:aws:s3:::my-bucket/*" }
     ]
   }
   ```
   `GetObject` is what makes the links work: a presigned link can only do what the key that signed it can do.
   Then `aws configure` with that user's access key.
2. **Bucket and songs:** keep Block Public Access on (the links grant access, the bucket stays private):
   ```bash
   aws s3 mb s3://my-bucket --region ap-south-1
   aws s3 cp songs/ s3://my-bucket/ --recursive --exclude "*" --include "*.mp3" --content-type audio/mpeg
   ```
   Keys must be `{id}.mp3`, the same names as in `songs/`. `--content-type audio/mpeg` lets browsers play them.
3. **Run** with the bucket's region (`AWS_REGION` defaults to `us-east-1`; a mismatch makes every link fail):
   ```bash
   USE_LOCAL=false S3_BUCKET=my-bucket AWS_REGION=ap-south-1 ./mvnw spring-boot:run
   ```
   No bucket CORS rule is needed: the player sets `audio.src`, which may load from another origin.

### Logs

At startup the active strategy is logged (it is chosen once from `USE_LOCAL`; restart to switch):

```
INFO S3StreamingStrategy    : Streaming strategy: S3 (bucket=my-bucket, region=ap-south-1, links valid PT1H, reused for PT59M). Clients download the audio from S3 directly.
INFO LocalStreamingStrategy : Streaming strategy: LOCAL (dir=/…/songs). This server sends the audio itself.
```

Then one line per stream request. `new` means a link was signed, `cached` that one from the last 59 minutes was
reused. The signed link itself is never logged: anyone holding it can download the file until it expires.

```
INFO S3StreamingStrategy    : Streaming song 1 from S3: s3://my-bucket/1.mp3 (new link)
INFO S3StreamingStrategy    : Streaming song 1 from S3: s3://my-bucket/1.mp3 (cached link)
INFO LocalStreamingStrategy : Streaming song 1 from local file 1.mp3
```

These lines (and `/metrics`) only show that a link was handed out, not that S3 delivered the audio. To see
the download, check the browser's Network tab: a `media` request to `my-bucket.s3.<region>.amazonaws.com/1.mp3`
with status 206. For bucket-side numbers (requests, bytes, 4xx errors), turn on S3 request metrics in the
bucket's Metrics tab.

### Frontend error handling

The player (`frontend/src/music-player/MusicPlayer.jsx`) logs through `frontend/src/utils/logger.js`
(timestamp, level, module; debug lines only in dev builds):

| Failure | Handling |
|---|---|
| `/stream/{id}` returns an error, or the backend is unreachable | Logged with the song id, status and the backend's `error` message (`Stream request failed …`); no source is set |
| The S3 link fails, typically because it expired during a pause of more than an hour | The player fetches a fresh link once and resumes at the same position (`Stream link failed, fetching a fresh one` → `Resumed with a fresh stream link`). If the fresh link fails too, it logs and stops |
| The song has no audio file (`fileThere: false`) | The card is dimmed, has no play button and ignores clicks; the player never requests a link for it |

### Testing the expired-link resume

**What happens:** after a pause longer than the link's lifetime, the browser's next request to S3 gets a 403.
The player asks `/stream/{id}` again. The backend signs a new link, because the old one left the cache a minute
before it expired. The player then seeks back to the saved position and plays again, if the listener pressed play.

**Coverage:**

| Part | How it's tested |
|---|---|
| Link contents, one cached link per song, fail fast without a bucket | Automated: `S3StreamingStrategyTest` (`./mvnw verify`) |
| A new link is issued once the cached one has expired | Manual, steps below |
| The player refreshes the link once, resumes at the same position, and gives up if the new link fails too | Manual, steps below (the frontend has no automated tests) |

**Manual test (about 2 minutes, against the real bucket).** Start the backend with a short link lifetime.
At 90s, links are reused for 45s, half the lifetime, because it's under 2 minutes:

```bash
BEATBOUND_S3_URLTTL=90s USE_LOCAL=false S3_BUCKET=my-bucket AWS_REGION=ap-south-1 ./mvnw spring-boot:run
```

1. Open the app with DevTools open (Console and Network tabs). Play song 1 for about 20 seconds, then pause.
2. Wait more than 90 seconds, then press play.
3. Check:
   - **Console:** `WARN [MusicPlayer] Stream link failed, fetching a fresh one {…, linkExpired: true}`, then
     `INFO [MusicPlayer] Resumed with a fresh stream link {trackId: '1', position: ~20}`
   - **Network:** a `403` from `my-bucket.s3.<region>.amazonaws.com/1.mp3`, a new `/api/music/stream/1`,
     then a `206` from S3 with a different `X-Amz-Date`
   - **Backend log:** a second `Streaming song 1 from S3: s3://my-bucket/1.mp3 (new link)`
   - **Player:** the song continues from about 0:20, not from the start
4. **The "give up" case:** pause again, delete `1.mp3` from the bucket (or stop the backend), wait more than 90
   seconds and press play. Expect one refresh attempt, then `ERROR … giving up` or `Stream request failed`,
   and no retry loop. Upload the file again afterwards.

Seeking while paused after the link has expired follows the same path, and resumes at the spot the listener
seeked to.

### Known gaps

- The backend returns a link for any valid id without checking the DB, so songs that aren't in the catalogue
  or have no file get a link that S3 answers with 404.
- Credentials aren't checked at startup: with none at all, `/stream` returns 500; with a deleted key or a wrong
  region, links are issued but S3 rejects them.
- `docker-compose.yml` doesn't pass AWS credentials to the backend container, so S3 mode only works when
  running the app directly.
- The link cache is shared by all listeners, so a link can be handed out with only minutes left (reused for 59
  of its 60 minutes). The player recovers, but reusing for half the lifetime would guarantee at least 30 minutes.
- The expired-link resume flow is only tested manually: there's no automated test for issuing a new link after
  the cache expires, and the frontend has no tests.

## Load testing (streaming)

This is one experiment on one laptop. It compares how much work the server does per play in local mode
and in S3 mode, under the same k6 load. k6 and the server ran on the same machine and competed for its CPU,
so the absolute numbers (requests/s, latency) describe that laptop on that day, not the server's production
capacity. The result is the comparison between the two modes.

### Machine and tools

All runs used one laptop, with k6 and the server on the **same machine**:

| | |
|---|---|
| Machine | MacBook, Intel Core i7-9750H @ 2.60GHz, 6 cores / 12 threads, 32 GB RAM, macOS 15.7.9 |
| Server | Spring Boot 3.5.6 on OpenJDK 17.0.16 (Maven 3.9.9), default JVM and Tomcat settings (200 worker threads) |
| Load generator | k6 v1.7.1 |
| Songs | `1.mp3` (5,079,298 bytes) and `2.mp3` (7,467,885 bytes), in `songs/` and in the S3 bucket |
| S3 | A private bucket in `ap-south-1` (Mumbai), reached over a home internet connection (~50–80 Mbps measured) |
| Server settings | `CACHE_TYPE=none` (neither stream path uses the DB or Redis); one INFO log line per stream request |

### Scripts

| Script | Mode | What one iteration does |
|---|---|---|
| `scripts/k6-stream-local.js` | `full` | Local mode: download the whole MP3 from the server (200) |
| | `range` | Local mode: a 256 KB `Range` request at a random offset (206) |
| | `notfound` | `/stream/999` (404) |
| `scripts/k6-stream-s3.js` | `link` | S3 mode: only `GET /api/music/stream/{id}` → `{ url }`. Everything the server does for a play |
| | `range` | S3 mode: get the link, then a 256 KB `Range` request to S3 at a random offset |
| | `full` | S3 mode: get the link, then the whole file from S3 |

`k6-stream-s3.js` times each step separately with its own metrics:
- `link_ms`: the backend
- `audio_ttfb_ms`: S3's time to first byte
- `audio_ms`: the whole S3 request
- `play_ms`: both steps together
- `audio_bytes`: the size of each audio response

`range` and `full` download real bytes from S3, billed as data transfer out (the first 100 GB a month are free).

### Metrics recorded

- **Client side (k6):**
  - requests/s
  - `http_req_duration` p50/p95/p99
  - `http_req_failed`
  - `data_received`: what the server sent, because k6 only talks to the server in local mode and in S3 `link` mode
- **Server side,** read from `/metrics` once a second during each run:
  - `process_cpu_usage`: the server's share of all 12 cores
  - `system_cpu_usage`: the whole machine
  - `jvm_threads_live_threads`

  For example:

  ```bash
  while true; do curl -s localhost:5001/metrics | grep -E '^(process_cpu_usage|system_cpu_usage|jvm_threads_live_threads) '; sleep 1; done
  ```

- **Checked against each other:** k6's request count, the `/metrics` count for `uri="/api/music/stream/{id}"` and the number of `Streaming song` log lines matched (143,598 in the S3 run).

### How to reproduce

```bash
docker compose up -d postgres                     # the app needs the DB to start

# S3 mode
USE_LOCAL=false S3_BUCKET=my-bucket AWS_REGION=ap-south-1 CACHE_TYPE=none ./mvnw spring-boot:run
MODE=link  VUS=10 DUR=20s k6 run scripts/k6-stream-s3.js       # repeat with VUS=150, 250, 300
MODE=range VUS=1  DUR=15s k6 run scripts/k6-stream-s3.js       # no other load: S3 as seen from this machine
MODE=range VUS=10 DUR=20s k6 run scripts/k6-stream-s3.js
MODE=full  VUS=5  DUR=20s k6 run scripts/k6-stream-s3.js

# Local mode (restart the server)
USE_LOCAL=true CACHE_TYPE=none ./mvnw spring-boot:run
MODE=full  VUS=10 DUR=20s k6 run scripts/k6-stream-local.js    # repeat with VUS=150, 250, 300
```

Run the `/metrics` loop above in a second terminal during each run, and leave a few seconds between runs.
Expect different absolute numbers on other machines and networks; compare the ratios.

### Results (2026-11-24)

Each row is a single 20s run, with k6 and the server sharing the laptop above. During the runs the machine
was at 83–93% total CPU, so from 150 VUs up the requests/s figures show where this laptop ran out of CPU,
not the server's ceiling. Each setting was run once, so run-to-run variance wasn't measured.

**Server cost, same load in both modes** (local `full` vs S3 `link`, 20s each):

| VUs | Local: req/s, p95, failed | S3: req/s, p95, failed | Server sent per request (local / S3) | Server CPU (local / S3) |
|---|---|---|---|---|
| 10 | 245, 88 ms, 0% | 6,209, 2.8 ms, 0% | 6.28 MB / 556 B | 42.7% / 36.7% |
| 150 | 171, 2.55 s, 4.5% | 8,345, 37 ms, 0% | 6.11 MB / 556 B | 50.3% / 48.5% |
| 250 | 159, 4.10 s, 24.5% | 8,106, 68 ms, 0% | 5.36 MB / 556 B | 44.3% / 46.5% |
| 300 | 213, 3.97 s, **55.6%** | 8,333, 72 ms, **0%** | 3.83 MB / 556 B | 45.1% / 47.4% |

- **Bytes per play:** in S3 mode the server sent ~11,000× fewer bytes per request (556 B vs ~6 MB). This comes from the design (it sends a link instead of the file), so it doesn't depend on the machine.
- **CPU per play:** at 10 VUs the server used ~21 ms of CPU per local download and ~0.7 ms per S3 link (server CPU share × 12 cores ÷ requests/s), about 30× less. These figures come from this laptop with k6 competing for the same cores. Expect the ratio to carry over to other machines, not the milliseconds.
- **Failures:** local failures were `unexpected EOF`, connections cut partway through a download. Local's requests/s rises at 300 VUs only because failed downloads end early. S3 `link` mode had no failures up to 300 VUs in these runs.
- **Threads:** both modes reached ~214 live threads (Tomcat's pool full) at 250+ VUs. After that, S3 requests only queued, while local downloads failed.

**S3 end to end** (link + audio from S3, over the home connection):

| Run | Plays/s | Link p50 | S3 first byte p50 / p95 | S3 request p50 / p95 | Downloaded |
|---|---|---|---|---|---|
| `range`, 1 VU | 6.9 | 0.98 ms | 58 ms / 90 ms | 138 ms / 187 ms | 28 MB |
| `range`, 10 VUs | 24 | 1.0 ms | 212 ms / 621 ms | 339 ms / 744 ms | 132 MB |
| `full`, 5 VUs | 1.6 | 1.1 ms | 160 ms / 392 ms | 2.6 s / 6.3 s | 221 MB |

At 10 VUs the limit was the internet connection (~6–10 MB/s total), not S3.

### What these numbers don't show

- **Production capacity.** The machine was the bottleneck (83–93% total CPU) because k6 and the server competed for it. The absolute throughput belongs to this laptop; the ratios are what carry over.
- **S3 timings include the home internet connection**, so they measure S3 as seen from here, not S3's capacity.
- **A VU is a tight loop, not a listener.** 300 VUs downloading nonstop is far more load than 300 people listening.
- **Server metrics in S3 mode count links handed out, not audio delivered.**
- **Not done yet:** running k6 from a separate machine or an EC2 instance in `ap-south-1`, modelling listeners with `constant-arrival-rate`, repeated runs to measure variance, and a run with per-request logging turned off.

## Configuration (env vars)

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `5001` | HTTP port |
| `USE_LOCAL` | `false` | `true` = stream from disk, `false` = presigned S3 URL |
| `SONGS_DIR` | `songs` | Folder with `{id}.mp3` files (local mode) |
| `S3_BUCKET` | — | Required in S3 mode |
| `AWS_REGION` | `us-east-1` | S3 region; must match the bucket's |
| `BEATBOUND_S3_URLTTL` | `1h` | How long a presigned link works (links are reused until 1 minute before) |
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
└── config/                   properties, CORS, request logging, S3 client, Redis cache, paging metric tag
scripts/                      seed-bulk.sql (1M synthetic songs), k6 load tests (catalogue, streaming)
observability/                Prometheus scrape config, Grafana data source and dashboard (provisioned)
```

Request flow: `controller → service → repository → database`. Tests mirror the same packages.
