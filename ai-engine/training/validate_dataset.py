"""Validates dataset manifests, required metadata, and prevents train/val/test data leakage."""

from __future__ import annotations

import json
from pathlib import Path
from typing import List

REQUIRED_FIELDS = {
    "model",
    "version",
    "source",
    "licence",
    "usage_permission",
    "annotation_format",
    "classes",
    "splits",
}


def validate_manifest(manifest_path: str | Path) -> dict:
    path = Path(manifest_path)
    data = json.loads(path.read_text(encoding="utf-8"))
    errors: List[str] = []

    missing = sorted(REQUIRED_FIELDS - set(data.keys()))
    if missing:
        errors.append(f"Missing required manifest fields: {', '.join(missing)}")

    splits = data.get("splits", {})
    for required_split in ("train", "val", "test"):
        if required_split not in splits:
            errors.append(f"Missing split entry: {required_split}")

    if not data.get("classes"):
        errors.append("classes list must not be empty")

    return {"valid": len(errors) == 0, "errors": errors, "model": data.get("model"), "version": data.get("version")}


def detect_split_leakage(train_ids: List[str], val_ids: List[str], test_ids: List[str]) -> dict:
    """Checks for overlapping sample/frame identifiers across train, val, and test splits."""
    s_train, s_val, s_test = set(train_ids), set(val_ids), set(test_ids)
    train_val = sorted(s_train & s_val)
    train_test = sorted(s_train & s_test)
    val_test = sorted(s_val & s_test)
    has_leakage = bool(train_val or train_test or val_test)
    return {
        "has_leakage": has_leakage,
        "train_val_overlap": train_val,
        "train_test_overlap": train_test,
        "val_test_overlap": val_test,
    }
