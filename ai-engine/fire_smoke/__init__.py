"""Prompt 4.6: Advisory fire & smoke detector with multi-frame persistence confirmation."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional
import numpy as np

ADVISORY_NOTE = (
    "ADVISORY ONLY: This AI signal does not replace certified fire or smoke detection systems."
)


@dataclass(frozen=True)
class FireSmokeEvent:
    camera_id: str
    event_type: str  # FIRE_SMOKE
    confidence: float
    timestamp: float
    advisory: bool = True
    disclaimer: str = ADVISORY_NOTE


class FireSmokeMonitor:
    """Requires multi-frame confirmation across min_duration_seconds to suppress transient glare/welding."""

    def __init__(
        self,
        camera_id: str,
        min_confidence: float = 0.65,
        min_frames: int = 5,
        min_duration_seconds: float = 3.0,
        cooldown_seconds: float = 60.0,
    ) -> None:
        self.camera_id = camera_id
        self.min_confidence = min_confidence
        self.min_frames = min_frames
        self.min_duration_seconds = min_duration_seconds
        self.cooldown_seconds = cooldown_seconds
        self._start_ts: Optional[float] = None
        self._hit_frames: int = 0
        self._last_emitted: Optional[float] = None

    def update(self, score: float, timestamp: float) -> Optional[FireSmokeEvent]:
        if score < self.min_confidence:
            self._start_ts = None
            self._hit_frames = 0
            return None

        if self._start_ts is None:
            self._start_ts = timestamp
            self._hit_frames = 1
            return None

        self._hit_frames += 1
        duration = timestamp - self._start_ts
        if (
            self._hit_frames >= self.min_frames
            and duration >= self.min_duration_seconds
            and (self._last_emitted is None or (timestamp - self._last_emitted) >= self.cooldown_seconds)
        ):
            self._last_emitted = timestamp
            return FireSmokeEvent(
                camera_id=self.camera_id,
                event_type="FIRE_SMOKE",
                confidence=round(score, 4),
                timestamp=timestamp,
            )
        return None
