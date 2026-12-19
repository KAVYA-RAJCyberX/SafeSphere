"""Frame preprocessing, FPS throttling, and JPEG snapshot encoding."""

from __future__ import annotations

from pathlib import Path
from typing import Optional
import cv2
import numpy as np


class FrameDecoder:
    def __init__(self, target_fps: float = 2.0, max_width: int = 960) -> None:
        self.min_interval = 1.0 / target_fps
        self.max_width = max_width
        self._last_ts: Optional[float] = None

    def should_process(self, timestamp: float) -> bool:
        if self._last_ts is None or (timestamp - self._last_ts) >= self.min_interval:
            self._last_ts = timestamp
            return True
        return False

    def resize(self, frame: np.ndarray) -> np.ndarray:
        height, width = frame.shape[:2]
        if width <= self.max_width:
            return frame
        scale = self.max_width / float(width)
        return cv2.resize(frame, (self.max_width, int(height * scale)))

    @staticmethod
    def save_snapshot(frame: np.ndarray, output_path: Path) -> str:
        output_path.parent.mkdir(parents=True, exist_ok=True)
        ok, encoded = cv2.imencode(".jpg", frame, [cv2.IMWRITE_JPEG_QUALITY, 85])
        if not ok:
            raise RuntimeError("Failed to encode JPEG snapshot")
        output_path.write_bytes(encoded.tobytes())
        return str(output_path)
