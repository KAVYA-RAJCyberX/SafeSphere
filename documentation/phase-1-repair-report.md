# SafeSphere AI — Phase 1 Repair Report

Date: 2026-12-19  
Scope: **Phase 1 — Fix the Existing Software** (per audit findings `RC-01`–`RC-10`, `RC-16`).

## Files Created
- `frontend/.eslintrc.json` — configures `next/core-web-vitals` so `npm run lint` runs non-interactively.
- `backend/src/main/resources/db/migration/V8__idempotency_key.sql` — adds `idempotency_key` column and unique partial index on `(tenant_id, idempotency_key)`.
- `ai-engine/service.py` — continuous multi-camera daemon reading YAML/env camera configs, loading zones from `/api/v1/edge/config`, reporting explicit model states (`READY`, `MODEL_NOT_CONFIGURED`, `MODEL_LOAD_FAILED`, `MODEL_INCOMPATIBLE`, `VALIDATION_REQUIRED`), tracking, evaluating zone rules, writing snapshots/JSON, publishing to NATS `events.detected`, and logging camera health/FPS.
- `edge-agent/edge_agent/service.py` — continuous outbound-only daemon consuming NATS `events.detected`, translating snake_case AI JSON to camelCase `EdgeEventRequest`, persisting to SQLite, retrying with exponential backoff + `Idempotency-Key`, sending 30s heartbeats to `/api/v1/edge/heartbeat`, and pulling config from `/api/v1/edge/config`.
- `backend/src/test/java/com/safesphere/Phase1FixesIntegrationTest.java` — Testcontainers integration test covering all Phase 1 backend fixes.
- `edge-agent/tests/test_payload_translation.py` — unit test for snake_case → camelCase payload translation.

## Files Modified
- `frontend/package.json` & `package-lock.json` — upgraded `next` from `14.2.21` to `14.2.35`, added `eslint@8.57.1` and `eslint-config-next@14.2.35`.
- `frontend/lib/api/endpoints.ts` — added optional `siteId` query parameter to `incidentsApi.list(siteId)`.
- `frontend/app/(app)/dashboard/page.tsx` — invalidated `["incidents"]`, `["analytics-summary"]`, and `["analytics-timeseries"]` TanStack queries on incoming SSE events, and wired `selectedSiteId` to `incidentsApi.list`.
- `backend/src/main/java/com/safesphere/licensing/LicenceSigner.java` — fails fast at startup if `prod` profile is active without RSA keys configured.
- `backend/src/main/java/com/safesphere/cameras/CameraController.java` — enforces active licence camera limit (`LicenceRepository.sumActiveMaxCameras`), returning `409 Conflict` when exceeded.
- `backend/src/main/java/com/safesphere/cameras/CameraRepository.java` — added `findAllByTenantIdAndSiteIdAndStatusNot`.
- `backend/src/main/java/com/safesphere/incidents/DetectionEvent.java` & `DetectionEventRepository.java` — mapped `idempotency_key` and added `findByTenantIdAndIdempotencyKey`.
- `backend/src/main/java/com/safesphere/incidents/EdgeEventIngestionService.java` — honors `Idempotency-Key` header for exact deduplication even outside the 60s window.
- `backend/src/main/java/com/safesphere/incidents/EdgeEventController.java` — added `Idempotency-Key` header, `POST /api/v1/edge/heartbeat`, and `GET /api/v1/edge/config` (never leaks raw or encrypted camera credentials).
- `backend/src/main/java/com/safesphere/auth/SecurityConfig.java` — permitted `/api/v1/edge/config` and `/api/v1/edge/heartbeat` (authenticated via `X-Edge-Device-Token`).
- `backend/src/main/java/com/safesphere/incidents/IncidentRepository.java`, `IncidentService.java`, `IncidentController.java` — added optional `?siteId=` filtering.
- `ai-engine/Dockerfile` — replaced `verify_phase4.py` with `CMD ["python", "service.py"]`.
- `edge-agent/Dockerfile` — replaced `time.sleep(3600)` with `CMD ["python", "-m", "edge_agent.service"]`.

## Actual Bugs Fixed
1. **RC-01**: AI Engine Docker container no longer exits after one-shot synthetic script.
2. **RC-02**: Edge Agent Docker container no longer sleeps forever — runs continuous NATS → SQLite → backend sync, heartbeat, and config pull.
3. **RC-03**: Fixed snake_case ↔ camelCase event payload mismatch via `translate_event_payload()`.
4. **RC-04**: Added `GET /api/v1/edge/config` authenticated by `X-Edge-Device-Token` (no credentials exposed).
5. **RC-05**: Enforced active licence camera limit on `POST /api/v1/cameras` (`409 Conflict`).
6. **RC-06**: Fixed `npm run lint` interactive failure.
7. **RC-07**: Added `V8__idempotency_key.sql` and exact `Idempotency-Key` deduplication.
8. **RC-08**: Dashboard now invalidates KPI/chart/incident caches on SSE events.
9. **RC-09**: Dashboard site selector now filters incidents via `?siteId=`.
10. **RC-10**: Added `POST /api/v1/edge/heartbeat`.
11. **RC-16**: `LicenceSigner` now fails fast in `prod` without RSA keys.

## Remaining Issues (Deferred to Later Phases)
- **RC-14**: Zero trained `.onnx` model weights exist for helmet, safety vest, fire, smoke, vehicle, or neural person detection (`MODEL_NOT_CONFIGURED`) — **Phase 2**.
- **RC-15**: `npm audit` still reports transitive dev-tool advisories (`5 moderate, 5 high, 1 critical`, including `eslint@8` / `glob`) after upgrading `next` to `14.2.35` — requires evaluating Next 15 + ESLint 9 upgrade separately.
- **RC-11 / RC-12**: Browser WebRTC/HLS RTSP playback and MinIO pre-signed snapshot viewing — **Phase 6**.
- **RC-13**: `/api/v1/users` CRUD, `PrivacyController`, password reset, TOTP MFA — **Phases 4–6**.
- **Live Docker rebuild**: Local dev servers (`8081`/`3000`) are running the previous JAR until restarted; `docker-compose.demo.yml` build/restart was not executed yet to avoid colliding with the active dev stack.
