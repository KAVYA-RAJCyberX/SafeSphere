# SafeSphere AI Engine

Modular Python 3.11 advisory video analytics pipeline:

`RTSP -> decode -> detect -> track -> rules -> events`

## Modules (`src/safesphere_ai/`)
- `config.py`: Environment-driven Pydantic configuration.
- `models.py`: Shared DTOs (`BoundingBox`, `Detection`, `TrackedObject`, `ZoneConfig`, `SafetyEvent`).
- `rtsp_reader.py`: RTSP/video stream reader with bounded reconnect backoff.
- `decoder.py`: FPS throttling, resizing, and JPEG snapshot encoding.
- `detector.py`: `BaseDetector` interface + `MockDetector` (non-AGPL, ONNX-ready hook).
- `tracker.py`: Lightweight IoU multi-object tracker.
- `geometry.py`: Ray-casting point-in-polygon helper.
- `rules.py`: `RESTRICTED_AREA`, `PPE_REQUIRED`, `FIRE_SMOKE`, and `VEHICLE` rules.
- `event_emitter.py`: 60s duplicate suppression + outbound HTTP delivery (`X-Edge-Device-Token`).
- `pipeline.py`: Connects all stages cleanly.

## Setup & Tests (Windows PowerShell)
```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\pytest.exe
```

*Advisory layer only — never replaces certified safety or fire systems.*
