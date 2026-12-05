# BeatBound

A full-stack music streaming app with a Spring Boot API, React frontend, PostgreSQL catalogue, Redis caching, and AWS S3 audio delivery.

[\[**Live demo**\]](https://ec2-52-66-167-127.ap-south-1.compute.amazonaws.com/)

## What it does

- Browse and search songs with page-based or cursor-based pagination.
- Stream audio from local files or play it directly from S3 using presigned URLs.
- Use Redis to cache catalogue reads, with PostgreSQL fallback if cache operations fail.
- Seed and benchmark a large synthetic catalogue.

## Stack

Java 17 · Spring Boot · PostgreSQL · Redis · React · AWS S3 · Docker

## Run locally

Start PostgreSQL and Redis:

```bash
docker compose up -d
```

Run the API:

```bash
./mvnw spring-boot:run
```

Run the test suite:

```bash
./mvnw verify
```

For the large-catalogue benchmark, see [`scripts/seed-bulk.sql`](scripts/seed-bulk.sql) and [`scripts/k6-catalog.js`](scripts/k6-catalog.js).

## Observability

Prometheus and Grafana run locally as an opt-in Compose profile:

```bash
docker compose --profile observability up -d prometheus grafana
```

Open Grafana at http://localhost:3000 for the **Beatbound** dashboard. It shows requests/s, latency and errors per route, offset vs cursor pagination, Tomcat threads, CPU, the DB connection pool and the Redis cache hit ratio. Prometheus is at http://localhost:9090.

To show k6's own numbers on the same dashboard:

```bash
export K6_PROMETHEUS_RW_SERVER_URL=http://localhost:9090/api/v1/write
export K6_PROMETHEUS_RW_TREND_AS_NATIVE_HISTOGRAM=true
export K6_SYSTEM_TAGS=status,method,name,scenario,expected_response
MODE=cursor VUS=10 DUR=15s k6 run -o experimental-prometheus-rw scripts/k6-catalog.js
```
