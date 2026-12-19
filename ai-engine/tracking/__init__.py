"""Prompt 4.3: ByteTrack-inspired two-stage IoU tracker (no face recognition or identity tracking)."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Dict, List, Tuple
from inference import Detection


@dataclass
class Track:
    track_id: int
    camera_id: str
    label: str
    confidence: float
    bbox: Tuple[float, float, float, float]
    missed_frames: int = 0

    def foot_point(self) -> Tuple[float, float]:
        x1, _, x2, y2 = self.bbox
        return ((x1 + x2) / 2.0, y2)


def bbox_iou(a: Tuple[float, float, float, float], b: Tuple[float, float, float, float]) -> float:
    ix1 = max(a[0], b[0])
    iy1 = max(a[1], b[1])
    ix2 = min(a[2], b[2])
    iy2 = min(a[3], b[3])
    inter = max(0.0, ix2 - ix1) * max(0.0, iy2 - iy1)
    if inter == 0.0:
        return 0.0
    area_a = max(0.0, a[2] - a[0]) * max(0.0, a[3] - a[1])
    area_b = max(0.0, b[2] - b[0]) * max(0.0, b[3] - b[1])
    union = area_a + area_b - inter
    return inter / union if union > 0.0 else 0.0


class ByteTrackLite:
    """Two-stage association tracker (high-confidence first, then low-confidence)."""

    def __init__(
        self,
        camera_id: str,
        high_thresh: float = 0.5,
        low_thresh: float = 0.1,
        iou_thresh: float = 0.25,
        max_missed: int = 10,
    ) -> None:
        self.camera_id = camera_id
        self.high_thresh = high_thresh
        self.low_thresh = low_thresh
        self.iou_thresh = iou_thresh
        self.max_missed = max_missed
        self._next_id = 1
        self._tracks: Dict[int, Track] = {}

    def _associate(self, dets: List[Detection], matched_track_ids: set[int]) -> Tuple[List[Track], List[Detection]]:
        matched_tracks: List[Track] = []
        unmatched_dets: List[Detection] = []
        for det in dets:
            best_tid = None
            best_score = self.iou_thresh
            for tid, tr in self._tracks.items():
                if tid in matched_track_ids or tr.label != det.label:
                    continue
                score = bbox_iou(tr.bbox, det.bbox)
                if score >= best_score:
                    best_score = score
                    best_tid = tid
            if best_tid is not None:
                matched_track_ids.add(best_tid)
                tr = self._tracks[best_tid]
                tr.bbox = det.bbox
                tr.confidence = det.confidence
                tr.missed_frames = 0
                matched_tracks.append(tr)
            else:
                unmatched_dets.append(det)
        return matched_tracks, unmatched_dets

    def update(self, detections: List[Detection]) -> List[Track]:
        high_dets = [d for d in detections if d.confidence >= self.high_thresh]
        low_dets = [d for d in detections if self.low_thresh <= d.confidence < self.high_thresh]

        matched_ids: set[int] = set()
        active, unmatched_high = self._associate(high_dets, matched_ids)
        low_matched, _ = self._associate(low_dets, matched_ids)
        active.extend(low_matched)

        for det in unmatched_high:
            tid = self._next_id
            self._next_id += 1
            tr = Track(
                track_id=tid,
                camera_id=self.camera_id,
                label=det.label,
                confidence=det.confidence,
                bbox=det.bbox,
                missed_frames=0,
            )
            self._tracks[tid] = tr
            matched_ids.add(tid)
            active.append(tr)

        for tid in list(self._tracks.keys()):
            if tid not in matched_ids:
                self._tracks[tid].missed_frames += 1
                if self._tracks[tid].missed_frames > self.max_missed:
                    del self._tracks[tid]

        return active
