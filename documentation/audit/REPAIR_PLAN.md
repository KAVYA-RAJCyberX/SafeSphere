# SafeSphere AI — Prioritised Repair Plan

Ordered strictly by dependency so the camera → AI → edge → backend → dashboard pipeline works reliably end to end. No large-scale refactoring is required — the core Spring Boot, PostgreSQL, Next.js, NATS, and Python module architecture is sound.

## Priority 1 — Application Startup, Build & Lint
1. Add `frontend/.eslintrc.json` (`next/core-web-vitals`) so `npm run lint` exits `0` (**RC-06**).
2. Add `spring.profiles.active=prod` fail-fast check for `LICENCE_RSA_PRIVATE_KEY` (**RC-16**).

## Priority 2 — Database, Auth & Contract Alignment
3. Enforce `LicenceRepository.sumActiveMaxCameras` inside `CameraController.createCamera` and add the 50/51 camera limit test (**RC-05**).
4. Add `GET /api/v1/edge/config` and `POST /api/v1/edge/heartbeat` authenticated by `X-Edge-Device-Token` (**RC-04**, **RC-10**).
5. Honor `Idempotency-Key` in `EdgeEventIngestionService` (**RC-07**).

## Priority 3 — Camera-to-Edge Continuous Services
6. Fix event payload translation (`snake_case` → `camelCase` `EdgeEventRequest` format) between `EventManager` and `edge-agent/uploader.py` (**RC-03**).
7. Replace `edge-agent/Dockerfile` placeholder with a real async service loop: consume NATS `events.detected` → SQLite → upload to `/api/v1/edge/events` → send 30s heartbeat → pull config → check licence (**RC-02**).
8. Replace `ai-engine/Dockerfile` placeholder with a continuous `service.py` daemon driven by `StreamManager` and backend-synced zones (**RC-01**, **RC-17**).

## Priority 4 — Model Configuration & Live Detection
9. Add an explicit model registry config (`models.yaml` / env vars) that cleanly reports `MODEL_NOT_CONFIGURED` for any missing model instead of silently failing (**RC-14**).
10. Collect/train permissively licensed ONNX models (person, helmet/vest PPE, fire/smoke, vehicle) on permitted factory footage and validate with `tests/evaluation/evaluate_accuracy.py` + safety professional review.

## Priority 5 — Dashboard & Incident Updates
11. Invalidate TanStack Query caches (`["incidents"]`, `["analytics-summary"]`) on SSE events in `dashboard/page.tsx` (**RC-08**).
12. Support `?siteId=` filtering on analytics and incidents endpoints (**RC-09**).

## Priority 6 — Evidence Snapshots & Browser RTSP Playback
13. Add MinIO pre-signed PUT/GET URL endpoints in backend and render snapshot images on `/incidents` (**RC-12**).
14. Expose MediaMTX WebRTC/HLS playback on `/live-cameras` for registered RTSP cameras (**RC-11**).

## Priority 7 — Security, Privacy & Remaining Features
15. Upgrade `next@14.2.21` to the latest patched release and re-run `npm audit` + Playwright E2E (**RC-15**).
16. Add `/api/v1/users` invite/disable CRUD, `PrivacyController` (retention, evidence access log, export/delete), password reset, and optional TOTP MFA (**RC-13**).

## Priority 8 — Live Verification & Release Sign-Off
17. Stream `sample_walk.mp4` into MediaMTX using host `ffmpeg` (**RC-18**), run the Docker Compose demo stack (`docker-compose.demo.yml`), and verify a real incident flows automatically from RTSP → `ai-engine` → NATS → `edge-agent` → backend → Dashboard SSE with **zero manual scripts**.
