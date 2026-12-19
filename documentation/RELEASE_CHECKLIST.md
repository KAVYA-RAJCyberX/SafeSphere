# SafeSphere AI — Final Release Checklist (`0.2.0-rc1`)

> **Status: RELEASE CANDIDATE — NOT LAUNCH-READY**
> SafeSphere AI is an advisory software layer and never replaces certified safety or fire detection systems.

## Completed & Verified in Phases 1–8
- [x] Continuous `ai-engine/service.py` and `edge-agent/edge_agent/service.py` entrypoints
- [x] Edge config sync (`GET /api/v1/edge/config`), heartbeat (`POST /api/v1/edge/heartbeat`), idempotency key deduplication, and licence camera limit enforcement
- [x] Fail-fast RSA licence key validation under `prod` profile
- [x] Phase 2 training/dataset/validation/ONNX-export/small-flame evaluation pipeline and model registry (`MODEL_NOT_CONFIGURED` honesty states)
- [x] Phase 3 Windows (`safesphere.ps1`), Linux (`safesphere.sh`), cross-platform `preflight.py`, and 11-step setup wizard UI
- [x] Phase 4 `PLATFORM_SUPPORT` role, configurable subscription plans, tenant subscriptions, RSA-signed replay-protected remote commands, and `/platform-admin` dashboard
- [x] Phase 5 KPI cards on `/platform-admin` and 6-state explicit camera pipeline health matrix on `/dashboard`
- [x] Phase 6 MediaMTX HLS/WebRTC playback relay endpoint (no raw RTSP/credentials in browser) and pure-JDK AWS SigV4 MinIO pre-signed PUT/GET evidence URLs
- [x] Phase 7 automated test suites green (`26/26` backend effective, `19/19` AI engine, `4/4` edge agent, frontend `tsc`, `lint`, `vitest 2/2`)
- [x] Phase 8 network-isolated production Docker Compose (`docker-compose.prod.yml`), `.env.prod.example`, and `release/RELEASE_MANIFEST.json`

## Launch Blockers (Must Be Completed Before Customer Launch)
- [ ] **Trained production AI models:** Provide legally licensed, trained, held-out-evaluated ONNX weights for Person, Helmet, Safety Vest, Fire, Smoke, and Vehicle (`MODEL_NOT_CONFIGURED`).
- [ ] **Live E2E hardware/container run:** Verify live USB webcam, live `ffmpeg` → MediaMTX → `ai-engine` → NATS → `edge-agent` → Backend → MinIO → Dashboard flow end-to-end.
- [ ] **Clean-machine installer tests:** Execute `safesphere.ps1` and `safesphere.sh` on clean Windows and Linux VMs, including upgrade, rollback, backup, and restore.
- [ ] **Dependency audit remediation:** Review and resolve remaining transitive dev-dependency advisories reported by `npm audit` (currently `5 moderate, 5 high, 1 critical` under `eslint@8`/`glob`).
- [ ] **TLS & secrets provisioning:** Deploy behind a TLS reverse proxy and provision production secrets (`JWT_SECRET`, `RTSP_ENCRYPTION_KEY`, `LICENCE_RSA_PRIVATE_KEY`, `LICENCE_RSA_PUBLIC_KEY`, MinIO keys) from a secrets manager.
