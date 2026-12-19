# SafeSphere AI — Model Deployment & Rollback Guide

## Model Storage
- Store `.onnx` weight files **outside git** (e.g., `/opt/safesphere/models/<name>/<version>/model.onnx`).
- Reference model paths and expected SHA-256 checksums in `registry.json` (template: `ai-engine/models/registry.example.json`) via `MODEL_REGISTRY_PATH`.

## Explicit Model States
Every model reports one of:
- `READY` — file present, checksum verified, validated.
- `MODEL_NOT_CONFIGURED` — no file path configured or file missing.
- `MODEL_LOAD_FAILED` — checksum mismatch or ONNX Runtime load error.
- `MODEL_INCOMPATIBLE` — input/output tensor mismatch.
- `VALIDATION_REQUIRED` — loaded, pending real-site evaluation sign-off.

Never silently fall back to a dummy model in production.

## Status API & Rollback
- Start status endpoint: `python ai-engine/models/status_api.py` → `GET http://127.0.0.1:8090/models/status`.
- `ModelRegistry.select_version()` retains previous version history so `ModelRegistry.rollback(name)` can revert immediately on regression.
