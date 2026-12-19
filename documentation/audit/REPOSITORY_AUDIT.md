# SafeSphere AI — Repository Audit

Audit date: 2026-12-19  
Repository: `https://github.com/KAVYA-RAJCyberX/SafeSphere.git`  
Method: Code inspection + live execution of builds, tests, Docker Compose, DB counts, and `npm audit`. No application code was refactored and no destructive DB operations were performed during this audit.

---

## 1. Architecture & Technology Stack Discovered

| Layer | Directory | Stack | Actual Entry Point |
| :--- | :--- | :--- | :--- |
| **Frontend** | `frontend/` | Next.js `14.2.21` (App Router), TypeScript, Tailwind CSS, TanStack Query, React Hook Form + Zod, Recharts, Lucide, `next-themes` | `next dev -p 3000` / `server.js` (standalone) |
| **Backend** | `backend/` | Java 21 target (built with JDK 22), Spring Boot `3.3.7`, Maven Wrapper `3.9.9`, Spring Security + JJWT `0.12.6`, Spring Data JPA, Flyway `V1–V7`, PostgreSQL 16, springdoc-openapi `2.6.0` | `com.safesphere.SafeSphereApplication` |
| **AI Engine** | `ai-engine/` | Python `3.11.9`, OpenCV (`opencv-python-headless 4.10.0.84`), NumPy `1.26.4`, Pydantic `2.10.3`, `httpx`, `pyyaml`, `onnxruntime 1.32.0`, `nats-py 2.17.0` | **Broken in Docker**: `CMD ["python", "verify_phase4.py"]`. Local manual script: `ai-engine/run_live_camera.py` |
| **Edge Agent** | `edge-agent/` | Python `3.11.9`, `httpx`, `nats-py`, `cryptography`, `psutil` | **Broken in Docker**: `CMD ["python", "-c", "import time; ... time.sleep(3600)"]` (no-op placeholder) |
| **Infrastructure** | `infrastructure/docker/` | Docker Compose (`postgres:16.6-alpine`, `redis:7.4.2-alpine`, `nats:2.10.24-alpine`, `pgsty/minio:RELEASE.2026-08-04T00-00-00Z`, `bluenviron/mediamtx:1.11.3-ffmpeg`) | `docker-compose.dev.yml` (dev), `docker-compose.demo.yml` (9-service demo) |

---

## 2. Live Runtime & Database State Observed

- **Ports reachable on `127.0.0.1`**: `3000` (frontend), `8081` (backend), `5433` (Postgres), `6379` (Redis), `4222` (NATS).
- **Host `ffmpeg`**: Present at `C:\Users\bhanw\Downloads\ffmpeg-9.1-essentials_build\ffmpeg\bin\ffmpeg.exe`.
- **Live PostgreSQL row counts (`safesphere`)**:
  - `tenants=1`, `users=1`, `sites=2`, `cameras=5`, `camera_zones=4`, `edge_devices=1`, `licences=1`, `detection_events=1`, `incidents=1`, `audit_logs=12`.
- **Model files found on disk**: **NONE.** Search for `*.onnx, *.pt, *.pth, *.tflite, *.weights, *.engine` returned only `onnxruntime/datasets/{logreg_iris,mul_1,sigmoid}.onnx` test fixtures inside `.venv`.

---

## 3. Feature Inventory

### Working (Verified Against Running Code / Tests)
- Multi-tenant JWT authentication (`HS256`, 15m access, 7d SHA-256 hashed refresh token rotation, logout revocation, BCrypt-12 passwords, 5-attempt / 15m login rate limiter).
- Multi-tenant isolation (`TenantContext`, `TenantFilterAspect`, explicit `findByIdAndTenantId` on cameras, zones, sites, incidents, analytics).
- Flyway schema migrations `V1–V7` (12 tables + 5 seeded roles).
- Security headers (`X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `CSP`) and CORS allow-list.
- Site creation/listing (`/api/v1/sites`).
- Camera creation/listing with **AES-256-GCM encryption** of stored URI (`v1:` prefix confirmed in Postgres; never leaked in API responses).
- Camera zone polygon save/list (`POST/GET /api/v1/cameras/{id}/zones`).
- Licence creation, extension, suspension, RSA-SHA256 signing & offline verification with 7-day grace period and 30-day expiry flagging job.
- Edge event ingestion (`POST /api/v1/edge/events`) authenticated by `X-Edge-Device-Token` with 60s duplicate suppression (`camera + type + zone`), strict incident workflow (`OPEN -> ACKNOWLEDGED -> RESOLVED | FALSE_POSITIVE`), escalation job, and tenant-scoped SSE stream (`/api/v1/incidents/stream`).
- Analytics summary, day/week time-series, RFC-4180 CSV export, and minimal `%PDF-1.4` export.
- Browser USB/webcam discovery (`enumerateDevices` + `getUserMedia` preview) and Python OpenCV discovery (`discovery.py` detected `usb://0` at `640×480`).
- Automated tests: Backend `23/23` (earlier run in session), AI Engine `15/15`, Edge Agent `3/3`, Frontend Vitest `2/2`, Playwright E2E `1/1`.

### Broken / Mismatched
1. **AI Engine Docker entrypoint** (`ai-engine/Dockerfile`): Runs one-shot synthetic `verify_phase4.py` and exits instead of running a continuous stream pipeline.
2. **Edge Agent Docker entrypoint** (`edge-agent/Dockerfile`): Runs `time.sleep(3600)` — never consumes NATS or uploads to backend.
3. **NATS-to-Backend payload contract mismatch**: `EventManager.record_event()` emits snake_case (`camera_id`, `zone_name`, `snapshot_path`, `bbox.x1/y1/x2/y2`), while backend `EdgeEventRequest` expects camelCase (`cameraId`, `zoneName`, `evidencePath`, `bbox.x/y/w/h`).
4. **Licence camera limit not enforced on `POST /api/v1/cameras`**: `LicenceRepository.sumActiveMaxCameras()` exists, but `CameraController.createCamera()` never calls it.
5. **ESLint broken**: `npm run lint` exits `1` (interactive prompt because `.eslintrc.json` is missing).
6. **Frontend `npm audit`**: `1 critical, 2 high` (`next@14.2.21` deprecated security advisory).

### Incomplete / Missing Implementation
- No **helmet/vest PPE ONNX model** (`MODEL_NOT_CONFIGURED`).
- No **fire/smoke ONNX model** (`MODEL_NOT_CONFIGURED`).
- No **vehicle ONNX model** (`MODEL_NOT_CONFIGURED`).
- No **neural person ONNX model** (`MODEL_NOT_CONFIGURED`; only built-in OpenCV HOG exists).
- No **backend heartbeat endpoint** (`POST /api/v1/edge/heartbeat`).
- No **MinIO pre-signed URL upload/download endpoints** for inline evidence snapshots on `/incidents`.
- No **WebRTC/HLS relay** from MediaMTX to browser for `rtsp://` playback on `/live-cameras`.
- No **`run_live_camera.py` dynamic zone loading** from backend API (currently uses hardcoded `Restricted Zone A`).
- No **`/api/v1/users` invite/disable CRUD** endpoints or UI.
- No **backend `PrivacyController`**, password reset flow, or TOTP MFA endpoints.
- **Dashboard site selector** filters camera counts only (not incidents or charts).
