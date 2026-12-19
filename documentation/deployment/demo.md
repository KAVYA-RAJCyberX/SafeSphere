# SafeSphere AI — Local Demo Deployment Guide

This guide launches the full 9-service SafeSphere AI demo stack locally using recorded or approved footage.

> **Advisory notice:** SafeSphere AI is an advisory software layer and never replaces certified safety or fire detection systems.

## Services in `docker-compose.demo.yml`
`postgres`, `redis`, `nats` (JetStream), `minio`, `mediamtx`, `backend`, `frontend`, `ai-engine`, and `edge-agent`.

## 1. Prepare Environment Variables
Copy `infrastructure/docker/.env.example` to `infrastructure/docker/.env` and ensure these variables are set (never commit `.env`):
- `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT`
- `REDIS_PASSWORD`, `REDIS_PORT`
- `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD`
- `JWT_SECRET` (min 32 chars)
- `RTSP_ENCRYPTION_KEY` (min 16 chars)
- `NEXT_PUBLIC_API_URL` (default `http://localhost:8081`)

## 2. Start the Demo Stack (One Command)
```bash
docker compose -f infrastructure/docker/docker-compose.demo.yml up -d --build
```

Check health:
```bash
docker compose -f infrastructure/docker/docker-compose.demo.yml ps
```

## 3. Seed Demo Tenant, Site, 10-Camera Licence, Camera & Restricted Zone
Ensure the demo `PLATFORM_ADMIN` user exists in Postgres, then run:
```bash
DEMO_ADMIN_PASSWORD=<your-demo-password> python infrastructure/demo/seed_demo.py
```
This creates:
- Demo site (`Pune Plant (Demo)`)
- 10-camera licence (`PPE`, `FIRE_SMOKE`, `ZONE`, `VEHICLE`)
- Camera pointing at `rtsp://mediamtx:8554/cam1`
- `RESTRICTED_AREA` polygon zone (`Restricted Loading Zone`)
- Edge device + one-time `edge_device_token`

## 4. Stream Sample Footage & View Live Incident
Push an approved sample video to MediaMTX:
```bash
ffmpeg -re -stream_loop -1 -i ai-engine/sample_walk.mp4 -c copy -f rtsp rtsp://localhost:8554/cam1
```
Open `http://localhost:3000`, sign in with your demo admin account, and watch **Dashboard** (SSE live feed) and **Incidents**.

## 5. Stop or Reset
- Stop (keep data): `docker compose -f infrastructure/docker/docker-compose.demo.yml down`
- Reset (wipe all volumes): `docker compose -f infrastructure/docker/docker-compose.demo.yml down -v`
