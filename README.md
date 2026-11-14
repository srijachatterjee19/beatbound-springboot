# Beatbound

Spring Boot port of the Node `music-streaming-backend`. Serves song metadata and streams MP3s
either from local disk (HTTP Range) or via presigned S3 URLs.

## Run

```bash
# local files from ./songs
USE_LOCAL=true ./mvnw spring-boot:run

# S3 presigned URLs (credentials from the AWS default chain: env vars, ~/.aws, IAM role)
S3_BUCKET=my-bucket AWS_REGION=ap-south-1 ./mvnw spring-boot:run
```

Tests: `./mvnw verify`. Docker: `docker build -t beatbound . && docker run -p 5001:5001 -e USE_LOCAL=true beatbound`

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

## Layout

```
com.beatbound
├── HomeController            GET /
├── config/                   properties, CORS, request logging
├── common/                   ApiResponse envelope, error handling
├── song/                     Song/License records, JSON-backed repository, controller
├── stream/                   StreamController + Local / S3 streaming strategies
└── metrics/                  /metrics/summary
```
