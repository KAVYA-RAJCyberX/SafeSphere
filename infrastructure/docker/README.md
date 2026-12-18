# SafeSphere AI — Local Development Infrastructure

This directory contains the Docker Compose setup for local backend and edge development.

## Services

| Service | Image | Ports | Purpose |
| :--- | :--- | :--- | :--- |
| PostgreSQL 16 | `postgres:16.6-alpine` | `5432` | Primary relational database (persistent volume `postgres_data`) |
| Redis 7 | `redis:7.4.2-alpine` | `6379` | Cache, rate limiting, and short-lived state |
| NATS (JetStream) | `nats:2.10.24-alpine` | `4222`, `8222` | Event streaming & monitoring (`http://localhost:8222`) |
| MinIO | `pgsty/minio:RELEASE.2026-08-04T00-00-00Z` | `9000`, `9001` | S3-compatible evidence storage & web console (`http://localhost:9001`) |
| MediaMTX | `bluenviron/mediamtx:1.11.3-ffmpeg` | `8554` | RTSP server for simulated camera streams |

## Prerequisites

1. Ensure Docker Desktop (or Docker Engine + Compose v2) is running.
2. Create your local `.env` file from the template:

   ```bash
   cp infrastructure/docker/.env.example infrastructure/docker/.env
   ```

   On Windows PowerShell:

   ```powershell
   Copy-Item infrastructure/docker/.env.example infrastructure/docker/.env
   ```

   Update any passwords in `infrastructure/docker/.env` if needed. Never commit `.env` to version control.

## Start Services

Start all services in the background and wait for healthchecks:

```bash
docker compose -f infrastructure/docker/docker-compose.dev.yml up -d
```

Check container status and health:

```bash
docker compose -f infrastructure/docker/docker-compose.dev.yml ps
```

View logs (all services or a specific one):

```bash
docker compose -f infrastructure/docker/docker-compose.dev.yml logs -f
docker compose -f infrastructure/docker/docker-compose.dev.yml logs -f postgres
```

## Stop Services

Stop and remove containers while preserving all persistent data volumes (`postgres_data`, `redis_data`, `nats_data`, `minio_data`):

```bash
docker compose -f infrastructure/docker/docker-compose.dev.yml down
```

## Reset Everything (Wipe Data)

Stop containers and **permanently delete all persistent volumes** (resets database, Redis, NATS JetStream, and MinIO):

```bash
docker compose -f infrastructure/docker/docker-compose.dev.yml down -v
```
