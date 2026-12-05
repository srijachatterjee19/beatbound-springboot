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
