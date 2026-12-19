"""Prompt 4.4: Pluggable helmet/vest PPE detection with temporal smoothing."""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Dict, List, Optional, Tuple
import numpy as np
from tracking import Track


@dataclass(frozen=True)
class PPEStatus:
    has_helmet: bool
    has_vest: bool
    confidence: float


@dataclass(frozen=True)
class PPEViolationEvent:
    camera_id: str
    track_id: int
    missing_items: List[str]
    confidence: float
    bbox: Tuple[float, float, float, float]
    timestamp: float
    event_type: str = "PPE_VIOLATION"
    advisory: bool = True


class PPEDetector(ABC):
    @abstractmethod
    def inspect_person(self, frame: np.ndarray, person_bbox: Tuple[float, float, float, float]) -> PPEStatus:
        """Inspect a cropped person region for helmet and safety vest."""


class PPEMonitor:
    """Raises PPE_VIOLATION only after persistence >= min_duration_seconds across >= min_frames."""

    def __init__(
        self,
        detector: PPEDetector,
        min_duration_seconds: float = 3.0,
        min_frames: int = 3,
        cooldown_seconds: float = 60.0,
    ) -> None:
        self.detector = detector
        self.min_duration_seconds = min_duration_seconds
        self.min_frames = min_frames
        self.cooldown_seconds = cooldown_seconds
        self._state: Dict[int, dict] = {}
        self._last_emitted: Dict[int, float] = {}

    def evaluate(self, frame: np.ndarray, tracks: List[Track], timestamp: float) -> List[PPEViolationEvent]:
        events: List[PPEViolationEvent] = []
        active_ids = set()

        for tr in tracks:
            if tr.label != "person":
                continue
            active_ids.add(tr.track_id)
            status = self.detector.inspect_person(frame, tr.bbox)
            missing = []
            if not status.has_helmet:
                missing.append("helmet")
            if not status.has_vest:
                missing.append("safety_vest")

            if not missing:
                self._state.pop(tr.track_id, None)
                continue

            st = self._state.get(tr.track_id)
            if st is None:
                self._state[tr.track_id] = {"start_ts": timestamp, "frames": 1, "missing": set(missing)}
                continue

            st["frames"] += 1
            st["missing"].update(missing)
            duration = timestamp - st["start_ts"]
            last_sent = self._last_emitted.get(tr.track_id)

            if (
                duration >= self.min_duration_seconds
                and st["frames"] >= self.min_frames
                and (last_sent is None or (timestamp - last_sent) >= self.cooldown_seconds)
            ):
                self._last_emitted[tr.track_id] = timestamp
                events.append(
                    PPEViolationEvent(
                        camera_id=tr.camera_id,
                        track_id=tr.track_id,
                        missing_items=sorted(st["missing"]),
                        confidence=status.confidence,
                        bbox=tr.bbox,
                        timestamp=timestamp,
                    )
                )

        for tid in list(self._state.keys()):
            if tid not in active_ids:
                self._state.pop(tid, None)
        return events
