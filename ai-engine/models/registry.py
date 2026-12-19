"""Versioned ModelRegistry with SHA-256 verification and explicit states (no silent dummy fallback)."""

from __future__ import annotations

import json
from dataclasses import dataclass, asdict
from pathlib import Path
from typing import Dict, List, Optional
from training.export_onnx import sha256_file

REQUIRED_MODELS = ("person", "helmet", "safety_vest", "fire", "smoke", "vehicle")


@dataclass
class ModelStatus:
    name: str
    version: str
    file_available: bool
    checksum_valid: Optional[bool]
    load_status: str  # READY | MODEL_NOT_CONFIGURED | MODEL_LOAD_FAILED | MODEL_INCOMPATIBLE | VALIDATION_REQUIRED
    device: str
    inference_status: str
    validation_status: str
    last_successful_inference: Optional[str] = None

    def to_dict(self) -> dict:
        return asdict(self)


class ModelRegistry:
    def __init__(self, registry_path: str | Path | None = None) -> None:
        self._entries: Dict[str, dict] = {}
        self._history: Dict[str, List[dict]] = {}
        if registry_path and Path(registry_path).exists():
            raw = json.loads(Path(registry_path).read_text(encoding="utf-8"))
            self._entries = dict(raw.get("active_models", {}))

    def status_all(self) -> List[ModelStatus]:
        statuses: List[ModelStatus] = []
        for name in REQUIRED_MODELS:
            entry = self._entries.get(name, {})
            path_str = entry.get("path", "") or ""
            version = entry.get("version", "none")
            device = entry.get("device", "cpu")
            expected_sha = entry.get("sha256", "") or ""
            val_status = entry.get("validation_status", "VALIDATION_REQUIRED")

            if not path_str:
                statuses.append(
                    ModelStatus(
                        name=name,
                        version=version,
                        file_available=False,
                        checksum_valid=None,
                        load_status="MODEL_NOT_CONFIGURED",
                        device=device,
                        inference_status="NOT_RUNNING",
                        validation_status=val_status,
                    )
                )
                continue

            model_path = Path(path_str)
            if not model_path.exists():
                statuses.append(
                    ModelStatus(
                        name=name,
                        version=version,
                        file_available=False,
                        checksum_valid=False,
                        load_status="MODEL_NOT_CONFIGURED",
                        device=device,
                        inference_status="NOT_RUNNING",
                        validation_status=val_status,
                    )
                )
                continue

            checksum_ok = True
            if expected_sha:
                checksum_ok = sha256_file(model_path).lower() == expected_sha.lower()

            if not checksum_ok:
                statuses.append(
                    ModelStatus(
                        name=name,
                        version=version,
                        file_available=True,
                        checksum_valid=False,
                        load_status="MODEL_LOAD_FAILED",
                        device=device,
                        inference_status="BLOCKED_CHECKSUM_MISMATCH",
                        validation_status=val_status,
                    )
                )
                continue

            statuses.append(
                ModelStatus(
                    name=name,
                    version=version,
                    file_available=True,
                    checksum_valid=True,
                    load_status="READY" if val_status == "VALIDATED" else "VALIDATION_REQUIRED",
                    device=device,
                    inference_status="IDLE",
                    validation_status=val_status,
                )
            )
        return statuses

    def select_version(self, name: str, entry: dict) -> None:
        if name in self._entries:
            self._history.setdefault(name, []).append(dict(self._entries[name]))
        self._entries[name] = dict(entry)

    def rollback(self, name: str) -> bool:
        hist = self._history.get(name, [])
        if not hist:
            return False
        self._entries[name] = hist.pop()
        return True
