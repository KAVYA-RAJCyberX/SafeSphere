"""Prompt 7.3: AI accuracy evaluation framework for labelled factory videos.

Computes precision, recall, false positives per camera per hour, and mean detection latency
per event type. Outputs a Markdown report.
"""

from __future__ import annotations

import argparse
import json
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, List


def evaluate(labels_data: dict, predictions_data: List[dict], match_window_seconds: float = 5.0) -> dict:
    videos = labels_data.get("videos", [])
    total_camera_hours = sum(float(v.get("duration_seconds", 0.0)) for v in videos) / 3600.0

    gt_by_type: Dict[str, List[dict]] = defaultdict(list)
    for v in videos:
        for ev in v.get("ground_truth_events", []):
            gt_by_type[ev["type"]].append({"video": v["file"], "timestamp_s": float(ev["timestamp_s"]), "matched": False})

    pred_by_type: Dict[str, List[dict]] = defaultdict(list)
    for p in predictions_data:
        pred_by_type[p["type"]].append({"video": p["video"], "timestamp_s": float(p["timestamp_s"])})

    all_types = sorted(set(gt_by_type.keys()) | set(pred_by_type.keys()))
    metrics: Dict[str, dict] = {}

    for ev_type in all_types:
        gts = gt_by_type[ev_type]
        preds = pred_by_type[ev_type]
        tp = 0
        fp = 0
        latencies: List[float] = []

        for pred in preds:
            match = None
            best_diff = match_window_seconds + 1.0
            for gt in gts:
                if gt["matched"] or gt["video"] != pred["video"]:
                    continue
                diff = abs(pred["timestamp_s"] - gt["timestamp_s"])
                if diff <= match_window_seconds and diff < best_diff:
                    best_diff = diff
                    match = gt
            if match is not None:
                match["matched"] = True
                tp += 1
                latencies.append(max(0.0, pred["timestamp_s"] - match["timestamp_s"]))
            else:
                fp += 1

        fn = sum(1 for g in gts if not g["matched"])
        precision = tp / (tp + fp) if (tp + fp) > 0 else 0.0
        recall = tp / (tp + fn) if (tp + fn) > 0 else 0.0
        fp_per_cam_hr = fp / total_camera_hours if total_camera_hours > 0 else 0.0
        avg_latency = sum(latencies) / len(latencies) if latencies else None

        metrics[ev_type] = {
            "tp": tp,
            "fp": fp,
            "fn": fn,
            "precision": round(precision, 4),
            "recall": round(recall, 4),
            "fp_per_camera_hour": round(fp_per_cam_hr, 2),
            "avg_latency_seconds": round(avg_latency, 2) if avg_latency is not None else None,
        }

    return {"total_camera_hours": round(total_camera_hours, 4), "per_event_type": metrics}


def render_markdown(report: dict, dataset_note: str) -> str:
    lines = [
        "# SafeSphere AI — Accuracy Evaluation Report",
        "",
        f"Generated: `{datetime.now(timezone.utc).isoformat()}`",
        f"Dataset: {dataset_note}",
        f"Total camera-hours evaluated: `{report['total_camera_hours']}`",
        "",
        "> **Review gate:** Before sharing any accuracy figure with a customer, evaluate on real, permitted factory footage and have a qualified safety professional review the results.",
        "",
        "| Event Type | TP | FP | FN | Precision | Recall | FP / Cam / Hr | Avg Latency (s) |",
        "| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |",
    ]
    if not report["per_event_type"]:
        lines.append("| _(no labelled events yet)_ | - | - | - | - | - | - | - |")
    else:
        for ev_type, m in report["per_event_type"].items():
            lat = f"{m['avg_latency_seconds']:.2f}" if m["avg_latency_seconds"] is not None else "N/A"
            lines.append(
                f"| {ev_type} | {m['tp']} | {m['fp']} | {m['fn']} | {m['precision']:.4f} | {m['recall']:.4f} | {m['fp_per_camera_hour']:.2f} | {lat} |"
            )
    return "\n".join(lines) + "\n"


def main() -> None:
    parser = argparse.ArgumentParser(description="Evaluate SafeSphere AI accuracy on labelled videos.")
    parser.add_argument("--labels", required=True, help="Path to ground-truth labels JSON")
    parser.add_argument("--predictions", required=True, help="Path to model predictions JSON")
    parser.add_argument("--output", default="accuracy_report.md")
    args = parser.parse_args()

    labels_data = json.loads(Path(args.labels).read_text(encoding="utf-8"))
    predictions_data = json.loads(Path(args.predictions).read_text(encoding="utf-8"))
    report = evaluate(labels_data, predictions_data)
    md = render_markdown(report, dataset_note=Path(args.labels).name)
    Path(args.output).write_text(md, encoding="utf-8")
    print(f"Accuracy report written to {args.output}")


if __name__ == "__main__":
    main()
