"""Small-flame vs larger-flame evaluator with candidate/uncertain classification."""

from __future__ import annotations

from typing import List


def classify_flame_observation(
    confidence: float,
    frames_seen: int,
    confirmed_threshold: float = 0.70,
    candidate_threshold: float = 0.40,
    uncertain_threshold: float = 0.20,
    min_confirm_frames: int = 3,
) -> str:
    """Separates confirmed, candidate, uncertain, and no-detection states."""
    if confidence >= confirmed_threshold and frames_seen >= min_confirm_frames:
        return "CONFIRMED_DETECTION"
    if confidence >= candidate_threshold:
        # Never suppress a single-frame high-priority flame observation silently
        return "CANDIDATE_REQUIRING_VERIFICATION"
    if confidence >= uncertain_threshold:
        return "UNCERTAIN_OBSERVATION"
    return "NO_DETECTION"


def compute_bucket_metrics(records: List[dict]) -> dict:
    """Computes precision, recall, F1, false-positive rate, and false-negative rate per size bucket."""
    buckets = {"small_flame": {"tp": 0, "fp": 0, "fn": 0}, "large_flame": {"tp": 0, "fp": 0, "fn": 0}}
    for r in records:
        b = buckets.setdefault(r["bucket"], {"tp": 0, "fp": 0, "fn": 0})
        gt = bool(r["is_flame"])
        pred = r["classification"] in ("CONFIRMED_DETECTION", "CANDIDATE_REQUIRING_VERIFICATION")
        if gt and pred:
            b["tp"] += 1
        elif (not gt) and pred:
            b["fp"] += 1
        elif gt and (not pred):
            b["fn"] += 1

    out = {}
    for name, c in buckets.items():
        tp, fp, fn = c["tp"], c["fp"], c["fn"]
        prec = tp / (tp + fp) if (tp + fp) > 0 else 0.0
        rec = tp / (tp + fn) if (tp + fn) > 0 else 0.0
        f1 = (2 * prec * rec / (prec + rec)) if (prec + rec) > 0 else 0.0
        fnr = fn / (tp + fn) if (tp + fn) > 0 else 0.0
        out[name] = {
            "tp": tp,
            "fp": fp,
            "fn": fn,
            "precision": round(prec, 4),
            "recall": round(rec, 4),
            "f1": round(f1, 4),
            "false_negative_rate": round(fnr, 4),
        }
    return out
