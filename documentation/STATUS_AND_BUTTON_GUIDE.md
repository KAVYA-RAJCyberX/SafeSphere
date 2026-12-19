# SafeSphere AI — Full System Status, Test Cases & Button Guide

This document explains **what is working right now**, **what each page and button does**, **why live camera AI detection requires running the Python AI engine**, and **what still requires real trained models or production services**.

> **Advisory notice:** SafeSphere AI is an advisory software layer. It never replaces certified safety or fire detection systems.

---

## 1. Why Cameras Don't Automatically Detect Incidents on Their Own

1. **Web browser (`localhost:3000`)** can preview your **local USB / built-in webcam** directly using WebRTC (`getUserMedia`), which is now enabled on both `/cameras` (**Preview**) and `/live-cameras` (**Start Live Feed**).
2. **Real AI detection** runs in the Python **`ai-engine`** service — not inside the browser. To detect people entering a restricted zone from your USB webcam or an RTSP stream and push incidents live onto the Dashboard and Incidents page, run:

```powershell
cd c:\Users\bhanw\Desktop\SafeSphere\ai-engine
$env:PYTHONPATH = "."
.\.venv\Scripts\python.exe run_live_camera.py `
  --source 0 `
  --camera-id <YOUR_CAMERA_UUID> `
  --edge-token <YOUR_EDGE_DEVICE_TOKEN>
```

- `--source 0` uses your laptop webcam (`usb://0`).
- `--source rtsp://localhost:8554/cam1` uses an RTSP stream pushed to MediaMTX.
- `--source sample_walk.mp4` uses a recorded sample video.

---

## 2. AI Detection Capabilities — Honest Status

| Capability | Status | Details |
| :--- | :--- | :--- |
| **USB Camera Discovery** (`discovery.py` & UI button) | **WORKING** | Verified detecting laptop camera `usb://0` (`640x480`). |
| **RTSP TCP Connector** (`camera_connector`) | **WORKING** | Connects to MediaMTX (`8554`), skips frames, reconnects with backoff (max 60s). Requires an active stream pushed to MediaMTX. |
| **Person Detection** (`OpenCVHogPersonDetector`) | **WORKING (CPU, Apache-2.0)** | Runs out of the box with no weights download. Best for upright full-body people; lower accuracy in clutter/low light than a fine-tuned ONNX model. |
| **ONNX Person Detector** (`OnnxPersonDetector`) | **READY (needs `.onnx` file)** | Supply a permissively licensed ONNX model (e.g. Apache-2.0 YOLOX-s / SSD-MobileNetV2). |
| **Tracking** (`ByteTrackLite`) | **WORKING** | Assigns per-camera `track_id` via two-stage IoU. No face recognition. |
| **Zone Intrusion (`ZONE_INTRUSION`)** | **WORKING** | Checks person foot point inside polygon with dwell duration, dedup, and cooldown. |
| **PPE (`helmet` / `safety_vest`)** | **FRAMEWORK READY (needs trained PPE model)** | `PPEMonitor` temporal smoothing (3s persistence) & eval script are built and tested. Requires a labelled real-factory dataset (`documentation/ai/ppe_dataset_requirements.md`). |
| **Fire & Smoke (`FIRE_SMOKE`)** | **FRAMEWORK READY (needs trained fire/smoke model)** | `FireSmokeMonitor` multi-frame confirmation + advisory disclaimer built and tested. Requires trained weights & real footage evaluation. |
| **Vehicle Detection (`VEHICLE`)** | **RULE READY** | Rule engine handles vehicle labels once supplied by a detector model. |
| **Face Blurring** (`event_manager/privacy.py`) | **WORKING** | Gaussian-blurs upper head region of detected person boxes before saving snapshots. |

---

## 3. Page-by-Page Button & Action Guide

### `/login` — Sign In
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Work Email / Password / Tenant Slug** | Validated with Zod | **WORKING** |
| **Sign in** | `POST /api/v1/auth/login` → stores JWT + refresh token + `safesphere_session` cookie → `GET /api/v1/auth/me` → redirects to `/dashboard` | **WORKING** |

### Sidebar & Top Bar (All Authenticated Pages)
| Element / Button | Action | Status |
| :--- | :--- | :--- |
| **Sidebar links** | Role-gated (`Users` & `Licence`: Admin only; `Tenants`: `PLATFORM_ADMIN` only) | **WORKING** |
| **Light / Dark toggle** | Switches Tailwind dark mode via `next-themes` | **WORKING** |
| **Logout icon** | `POST /api/v1/auth/logout` (revokes refresh token in DB), clears tokens/cookie, redirects to `/login` | **WORKING** |

### `/dashboard` — Safety Operations Dashboard
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **All Sites dropdown** | Filters camera online/offline count client-side | **WORKING** |
| **KPI Cards** (Open Incidents, Incidents Today, Cameras Online, Edge Health) | Live data from `GET /api/v1/incidents`, `/api/v1/cameras`, `/api/v1/analytics/summary` | **WORKING** |
| **Incidents by Type / Per Day charts** | Recharts fed by real API data | **WORKING** |
| **Live Incident Feed (SSE)** | Streams `GET /api/v1/incidents/stream` (`incident-created`, `incident-updated`, `incident-escalated`) | **WORKING** |

### `/live-cameras` — Live Cameras
| Element / Button | Action | Status |
| :--- | :--- | :--- |
| **Start Live Feed (USB / Webcam)** | Opens local webcam via `navigator.mediaDevices.getUserMedia` inside the camera card | **WORKING** |
| **Stop Feed** | Stops all active MediaStream tracks | **WORKING** |
| **Browser-side RTSP playback** | Browsers cannot play raw `rtsp://` natively without WebRTC/HLS transcoding | **NOT IMPLEMENTED** (use MediaMTX HLS/WebRTC or `run_live_camera.py`) |

### `/cameras` — Cameras & Zones
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Detect USB / Local Cameras** | Requests camera permission, lists attached webcams (`usb://0`, etc.) | **WORKING** |
| **Preview / Stop** | Previews detected USB webcam inline | **WORKING** |
| **Use This** | Prefills camera name and `usb://<index>` into the Add Camera form | **WORKING** |
| **IP / RTSP \| USB / Webcam \| Sample Video** | Switches source type prefix and placeholder (`rtsp://`, `usb://`, `file://`) | **WORKING** |
| **Add Camera** | `POST /api/v1/cameras` (encrypts URI with AES-256-GCM; never returns secret) | **WORKING** |
| **Zone Editor** | Opens SVG polygon drawer and loads `GET /api/v1/cameras/{id}/zones` | **WORKING** |
| **Click on dark SVG frame** | Adds polygon vertex (min 3 points) | **WORKING** |
| **Reset** | Clears unsaved polygon vertices | **WORKING** |
| **Save Zone (N)** | `POST /api/v1/cameras/{id}/zones` (`RESTRICTED_AREA` or `PPE_REQUIRED`) | **WORKING** |

### `/incidents` — Incidents
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Status / Date filters** | Filters incidents table by `OPEN`, `ACKNOWLEDGED`, `RESOLVED`, `FALSE_POSITIVE`, or date | **WORKING** |
| **Table row click** | Opens Incident Detail panel with timestamps, notes, and FP reason | **WORKING** |
| **Acknowledge** | `PATCH /api/v1/incidents/{id}/status` (`OPEN → ACKNOWLEDGED`) | **WORKING** |
| **Resolve** | `PATCH /api/v1/incidents/{id}/status` (`ACKNOWLEDGED → RESOLVED`) | **WORKING** |
| **False Positive** | `PATCH /api/v1/incidents/{id}/status` (`→ FALSE_POSITIVE`, saves feedback reason) | **WORKING** |
| **Invalid transition** (e.g. `OPEN → RESOLVED`) | Rejected by backend with `409 Conflict` and shown in error banner | **WORKING** |
| **Snapshot image preview in UI** | Backend stores `evidence_path`; MinIO pre-signed GET URL endpoint not yet wired into UI | **PARTIAL** |

### `/reports` — Reports & Analytics
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Per Day / Per Week dropdown** | Calls `GET /api/v1/analytics/incidents/timeseries?bucket=day\|week` | **WORKING** |
| **CSV** | Downloads `GET /api/v1/analytics/reports/incidents.csv` (tenant-scoped) | **WORKING** |
| **PDF** | Downloads `GET /api/v1/analytics/reports/incidents.pdf` (`%PDF-1.4`, tenant-scoped) | **WORKING** |

### `/sites` — Sites
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Create Site** | `POST /api/v1/sites` (admin roles only) | **WORKING** |
| **Sites table** | `GET /api/v1/sites` (paginated, tenant-scoped) | **WORKING** |

### `/users` — Users & Roles
| Element / Button | Action | Status |
| :--- | :--- | :--- |
| **Current Signed-In User & Role Matrix** | Displays active JWT profile and RBAC definitions | **WORKING** |
| **Invite / Disable user UI** | Needs dedicated `/api/v1/users` CRUD endpoints | **NOT YET IMPLEMENTED** |

### `/licence` — Licence Management
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Lookup** | `GET /api/v1/licences/{id}` | **WORKING** |
| **Suspend Licence** | `POST /api/v1/licences/{id}/suspend` (`PLATFORM_ADMIN` only) | **WORKING** |
| **Create / Extend form in UI** | Backend APIs work (`POST /api/v1/licences`, `/{id}/extend`); UI lookup/suspend only for now | **PARTIAL** |

### `/tenants` — Tenants (`PLATFORM_ADMIN` only)
| Element / Button | Action / Backend Call | Status |
| :--- | :--- | :--- |
| **Create Tenant** | `POST /api/v1/tenants` | **WORKING** |
| **Tenants table** | `GET /api/v1/tenants` | **WORKING** |

### `/settings` — Settings
| Element / Button | Action | Status |
| :--- | :--- | :--- |
| **Light / Dark buttons** | Switches UI theme | **WORKING** |
| **Backend URL display** | Shows configured `NEXT_PUBLIC_API_URL` | **WORKING** |

---

## 4. Automated Test Status (`44 / 44 Passing`)
- **Backend** (JUnit 5 + Testcontainers PostgreSQL 16): `23 passed`
- **AI Engine** (`pytest`): `15 passed`
- **Edge Agent** (`pytest`): `3 passed`
- **Frontend Component** (`vitest`): `2 passed`
- **Frontend Live E2E** (`playwright`): `1 passed` (`login → create camera → see incident view`)

---

## 5. Known Remaining Gaps Before Production Pilot
1. Train & plug in permissively licensed ONNX models for **person**, **PPE (helmet/vest)**, **fire/smoke**, and **vehicle** on real, permitted factory footage.
2. Add **MinIO pre-signed URL** upload/download endpoints so incident snapshots render inline on `/incidents`.
3. Add **WebRTC/HLS** relay from MediaMTX to the browser for live `rtsp://` playback on `/live-cameras`.
4. Add `/api/v1/users` invite/disable CRUD + UI, password reset, optional TOTP MFA, and upgrade `next@14.2.21` to the latest patched version.
5. Migrate `LoginRateLimiter` to Redis for multi-instance deployments and enforce non-empty `LICENCE_RSA_PRIVATE_KEY` in `prod`.
