# SafeSphere AI — Root-Cause Report

All issues below are grounded in inspected source code, database queries, and executed commands.

## Detection Model Status Table

| Capability | File Present? | Format | Backend | Licence | Real Inference Tested? | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **A. Person detection** | No `.onnx` file (built-in OpenCV HOG only) | HOG / ONNX | OpenCV CPU / ONNX Runtime | Apache 2.0 | Smoke-tested HOG on `sample_walk.mp4` | **PARTIAL** (ONNX `MODEL_NOT_CONFIGURED`) |
| **B. Helmet detection** | **No** | N/A | N/A | N/A | No | **MODEL_NOT_CONFIGURED** |
| **C. Safety vest detection** | **No** | N/A | N/A | N/A | No | **MODEL_NOT_CONFIGURED** |
| **D. Fire detection** | **No** | N/A | N/A | N/A | No | **MODEL_NOT_CONFIGURED** |
| **E. Smoke detection** | **No** | N/A | N/A | N/A | No | **MODEL_NOT_CONFIGURED** |
| **F. Vehicle detection** | **No** | N/A | N/A | N/A | No | **MODEL_NOT_CONFIGURED** |
| **G. Restricted-zone intrusion** | N/A (geometry rule) | Polygon JSONB | `ZoneRulesEngine` | Original | Verified with `sample_walk.mp4` + JUnit | **WORKS** (when fed person detections) |

---

## 1. Confirmed Bugs

| Issue ID | Severity | Affected Feature | Root Cause | Evidence | Fix | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **RC-01** | **Critical** | AI Engine Container | `ai-engine/Dockerfile` runs one-shot `verify_phase4.py` and exits instead of a continuous multi-camera pipeline. | `ai-engine/Dockerfile` line 15 (`CMD ["python", "verify_phase4.py"]`) | Replace with a continuous `service.py` daemon driven by `StreamManager`. | Container stays running and logs per-camera FPS + events. |
| **RC-02** | **Critical** | Edge Agent Container | `edge-agent/Dockerfile` runs `time.sleep(3600)` instead of consuming NATS and uploading events/heartbeats. | `edge-agent/Dockerfile` line 13 | Replace with a continuous async loop running `consume_events_once`, `CloudUploader.flush`, heartbeat, and licence check. | Event published to NATS arrives in Postgres `incidents` via `edge-agent`. |
| **RC-03** | **Critical** | Event Delivery (AI → Edge → Backend) | Payload schema mismatch: `EventManager.record_event` emits snake_case (`camera_id`, `zone_name`, `snapshot_path`, `bbox.x1/y1/x2/y2`), while backend `EdgeEventRequest` requires camelCase (`cameraId`, `zoneName`, `evidencePath`, `bbox.x/y/w/h`). | `ai-engine/event_manager/__init__.py` vs `backend/.../EdgeEventRequest.java` | Add a canonical `to_edge_api_payload()` translator in `edge-agent/uploader.py` (or standardize `EventManager` output). | `edge-agent` posts to `/api/v1/edge/events` and receives `201`. |
| **RC-04** | **High** | Edge Config Sync Auth | `ConfigSyncClient.pull_cameras_and_zones` requires a **Bearer JWT**, but the edge agent only has an **`X-Edge-Device-Token`**. | `edge-agent/edge_agent/config_sync.py` vs `CameraController.java` | Add `GET /api/v1/edge/config` authenticated by `X-Edge-Device-Token`. | Edge agent pulls its tenant/site cameras and zones using device token only. |
| **RC-05** | **High** | Licence Camera Limit Enforcement | `CameraController.createCamera` never checks `LicenceRepository.sumActiveMaxCameras`. | `backend/.../CameraController.java` | Enforce active licence limit before saving; return `409 Conflict` when exceeded. | Test adding camera 51 on a 50-camera licence returns `409`. |
| **RC-06** | **High** | `npm run lint` | Interactive ESLint setup prompt causes `next lint` to fail with exit code `1`. | `frontend/` missing `.eslintrc.json` | Add `.eslintrc.json` (`extends: "next/core-web-vitals"`). | `npm run lint` exits `0`. |
| **RC-07** | **Medium** | `Idempotency-Key` Ignored | Backend `EdgeEventIngestionService` ignores the `Idempotency-Key` header sent by `edge-agent`. | `backend/.../EdgeEventController.java` | Persist `external_event_id` (unique per tenant) or deduplicate on header. | Replaying the same `Idempotency-Key` never creates a duplicate event. |
| **RC-08** | **Medium** | Dashboard SSE Cache Staleness | `useIncidentStream` appends to local feed state, but does not invalidate `["incidents"]` or `["analytics-summary"]` TanStack queries. | `frontend/app/(app)/dashboard/page.tsx` | Call `queryClient.invalidateQueries(...)` when a new SSE event arrives. | KPI cards update live when an incident is ingested. |
| **RC-09** | **Medium** | Dashboard Site Selector | Changing the site dropdown only filters camera count, not incidents or charts. | `frontend/app/(app)/dashboard/page.tsx` | Pass `?siteId=` to backend summary/incidents endpoints. | Switching sites updates KPIs and charts. |

## 2. Missing Implementation

| Issue ID | Severity | Affected Feature | Root Cause | Evidence | Fix | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **RC-10** | **High** | Edge Heartbeat API | Backend has no `POST /api/v1/edge/heartbeat` endpoint to receive `edge-agent/heartbeat.py` telemetry. | `EdgeEventController.java` has `/events` only | Add `POST /api/v1/edge/heartbeat` updating `edge_devices.last_heartbeat`, `version`, `status`. | Dashboard displays live edge server CPU/RAM/heartbeat time. |
| **RC-11** | **High** | Browser RTSP Playback | Browsers cannot play raw `rtsp://` streams; `/live-cameras` only previews local USB webcams via `getUserMedia`. | `frontend/app/(app)/live-cameras/page.tsx` | Enable MediaMTX WebRTC/HLS output and embed `<video>` HLS/WebRTC player. | Registered RTSP stream plays in `/live-cameras`. |
| **RC-12** | **Medium** | Evidence Snapshot Viewing | Backend stores `evidence_path` string only; no MinIO pre-signed PUT/GET URL endpoints exist. | `IncidentController.java` | Add MinIO S3 pre-signed upload (edge) and download (dashboard) endpoints. | `/incidents` renders snapshot image inline. |
| **RC-13** | **Medium** | Users, Privacy, Password Reset, TOTP | No `/api/v1/users` invite/disable CRUD, `PrivacyController`, password reset, or TOTP MFA endpoints exist yet. | `backend/src/main/java/com/safesphere/` | Implement endpoints and corresponding UI forms. | Integration tests pass for each endpoint. |

## 3. Missing Model / Data Dependencies

| Issue ID | Severity | Affected Feature | Root Cause | Evidence | Fix | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **RC-14** | **Critical** | PPE, Fire, Smoke, Vehicle, Neural Person | **Zero** trained `.onnx` model weights exist in the repo. | `Get-ChildItem -Recurse -Include *.onnx,*.pt,*.pth,*.tflite` | Obtain/train permissively licensed ONNX models (e.g., Apache-2.0 YOLOX-s / SSD-MobileNetV2) on permitted factory data and wire paths via env vars. | Evaluate on labelled held-out factory videos with safety professional review. |

## 4. Environment / Configuration Issues

| Issue ID | Severity | Affected Feature | Root Cause | Evidence | Fix | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **RC-15** | **High** | Frontend Dependencies | `npm audit` reports `1 critical, 2 high` (`next@14.2.21` deprecated security advisory). | `npm audit --json` → `{"high":2,"critical":1,"total":3}` | Upgrade `next` to the latest patched version and re-test build + E2E. | `npm audit` reports 0 critical/high. |
| **RC-16** | **Medium** | Production RSA Keys | `LicenceSigner` generates ephemeral RSA keys when `LICENCE_RSA_PRIVATE_KEY` is blank. | `LicenceSigner.java` | Fail fast at startup when `spring.profiles.active=prod` and keys are blank. | Unit test asserts startup fails in `prod` without key. |
| **RC-17** | **Medium** | `run_live_camera.py` Hardcoded Zone | Uses hardcoded `Restricted Zone A` instead of calling `load_zones_from_backend`. | `ai-engine/run_live_camera.py` | Load camera zones from `GET /api/v1/edge/config` (once RC-04 is implemented). | Editing a zone in the UI updates the detector without code changes. |

## 5. Hardware / Camera Limitations

| Issue ID | Severity | Affected Feature | Root Cause | Evidence | Fix | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **RC-18** | **Low** | Laptop USB / RTSP Streams | Only 1 local USB camera (`usb://0`, `640×480`) exists on this laptop, and no live `ffmpeg`/IP camera is currently pushing to MediaMTX `cam1`. | `discovery.py` output; MediaMTX port `8554` is OPEN with no publisher | Push sample video via host `ffmpeg` (`C:\Users\bhanw\Downloads\ffmpeg-9.1-essentials_build\ffmpeg\bin\ffmpeg.exe`) for RTSP testing. | `CameraConnector` reaches `CONNECTED` and logs FPS. |
