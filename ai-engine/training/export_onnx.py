"""Generates SHA-256 checksums, model metadata JSON, and validates ONNX Runtime loading."""

from __future__ import annotations

import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path
from typing import List


def sha256_file(path: str | Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def write_model_metadata(
    onnx_path: str | Path,
    model_name: str,
    version: str,
    classes: List[str],
    input_size: List[int],
    licence: str,
) -> Path:
    p = Path(onnx_path)
    meta = {
        "model_name": model_name,
        "version": version,
        "format": "ONNX",
        "sha256": sha256_file(p),
        "classes": classes,
        "input_size": input_size,
        "licence": licence,
        "created_at": datetime.now(timezone.utc).isoformat(),
    }
    meta_path = p.with_suffix(".meta.json")
    meta_path.write_text(json.dumps(meta, indent=2), encoding="utf-8")
    return meta_path


def verify_onnx_load(onnx_path: str | Path) -> dict:
    """Attempts to initialize an ONNX Runtime CPU session and returns input/output metadata."""
    import onnxruntime as ort

    p = Path(onnx_path)
    if not p.exists():
        return {"ok": False, "state": "MODEL_NOT_CONFIGURED", "error": f"File not found: {p}"}
    try:
        sess = ort.InferenceSession(str(p), providers=["CPUExecutionProvider"])
        return {
            "ok": True,
            "state": "READY",
            "inputs": [{"name": i.name, "shape": i.shape} for i in sess.get_inputs()],
            "outputs": [{"name": o.name, "shape": o.shape} for o in sess.get_outputs()],
        }
    except Exception as exc:
        return {"ok": False, "state": "MODEL_LOAD_FAILED", "error": str(exc)}
