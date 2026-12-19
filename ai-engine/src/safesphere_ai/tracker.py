"""Lightweight IoU multi-object tracker assigning stable track IDs across frames."""

from __future__ import annotations

from typing import Dict, List
from safesphere_ai.models import BoundingBox, Detection, TrackedObject


def compute_iou(a: BoundingBox, b: BoundingBox) -> float:
    ix1 = max(a.x1, b.x1)
    iy1 = max(a.y1, b.y1)
    ix2 = min(a.x2, b.x2)
    iy2 = min(a.y2, b.y2)
    inter = max(0.0, ix2 - ix1) * max(0.0, iy2 - iy1)
    if inter == 0.0:
        return 0.0
    area_a = max(0.0, a.x2 - a.x1) * max(0.0, a.y2 - a.y1)
    area_b = max(0.0, b.x2 - b.x1) * max(0.0, b.y2 - b.y1)
    union = area_a + area_b - inter
    return inter / union if union > 0.0 else 0.0


class IoUTracker:
    def __init__(self, iou_threshold: float = 0.3, max_missed: int = 5) -> None:
        self.iou_threshold = iou_threshold
        self.max_missed = max_missed
        self._next_id = 1
        self._tracks: Dict[int, TrackedObject] = {}

    def update(self, detections: List[Detection]) -> List[TrackedObject]:
        matched_tracks: set[int] = set()
        results: List[TrackedObject] = []

        for det in detections:
            best_id = None
            best_iou = self.iou_threshold
            for tid, track in self._tracks.items():
                if tid in matched_tracks or track.label != det.label:
                    continue
                score = compute_iou(track.bbox, det.bbox)
                if score >= best_iou:
                    best_iou = score
                    best_id = tid

            if best_id is not None:
                matched_tracks.add(best_id)
                updated = TrackedObject(
                    track_id=best_id,
                    label=det.label,
                    confidence=det.confidence,
                    bbox=det.bbox,
                    missed_frames=0,
                )
                self._tracks[best_id] = updated
                results.append(updated)
            else:
                tid = self._next_id
                self._next_id += 1
                created = TrackedObject(
                    track_id=tid,
                    label=det.label,
                    confidence=det.confidence,
                    bbox=det.bbox,
                    missed_frames=0,
                )
                self._tracks[tid] = created
                matched_tracks.add(tid)
                results.append(created)

        stale_ids = []
        for tid, track in self._tracks.items():
            if tid not in matched_tracks:
                track.missed_frames += 1
                if track.missed_frames > self.max_missed:
                    stale_ids.append(tid)
        for tid in stale_ids:
            del self._tracks[tid]

        return results
