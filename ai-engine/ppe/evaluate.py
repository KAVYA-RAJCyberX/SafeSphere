"""Prompt 4.4: Evaluation script for PPE violation precision, recall, and false positives per hour."""

from __future__ import annotations

import json
from pathlib import Path


def compute_metrics(tp: int, fp: int, fn: int, total_hours: float) -> dict:
    precision = tp / (tp + fp) if (tp + fp) > 0 else 0.0
    recall = tp / (tp + fn) if (tp + fn) > 0 else 0.0
    fp_per_hour = fp / total_hours if total_hours > 0 else 0.0
    return {
        "precision": round(precision, 4),
        "recall": round(recall, 4),
        "false_positives_per_hour": round(fp_per_hour, 2),
    }


def evaluate_predictions(ground_truth_json: str, predictions_json: str, total_hours: float) -> dict:
    gt = json.loads(Path(ground_truth_json).read_text(encoding="utf-8"))
    preds = json.loads(Path(predictions_json).read_text(encoding="utf-8"))
    gt_set = {(g["video"], g["track_id"], tuple(sorted(g["missing_items"]))) for g in gt}
    pred_set = {(p["video"], p["track_id"], tuple(sorted(p["missing_items"]))) for p in preds}

    tp = len(gt_set & pred_set)
    fp = len(pred_set - gt_set)
    fn = len(gt_set - pred_set)
    return compute_metrics(tp, fp, fn, total_hours)


if __name__ == "__main__":
    print("Usage: import evaluate_predictions(ground_truth_json, predictions_json, total_hours)")
