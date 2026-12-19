"""RTSP / video stream reader with bounded reconnect backoff."""

from __future__ import annotations

import logging
import time
from typing import Iterator, Optional, Tuple
import cv2
import numpy as np

logger = logging.getLogger(__name__)


class RtspReader:
    def __init__(self, source: str, reconnect_delay_s: float = 2.0, max_reconnects: int = 5) -> None:
        self.source = source
        self.reconnect_delay_s = reconnect_delay_s
        self.max_reconnects = max_reconnects
        self._cap: Optional[cv2.VideoCapture] = None

    def open(self) -> bool:
        self.close()
        self._cap = cv2.VideoCapture(self.source)
        return self._cap.isOpened()

    def close(self) -> None:
        if self._cap is not None:
            self._cap.release()
            self._cap = None

    def frames(self, max_frames: Optional[int] = None) -> Iterator[Tuple[float, np.ndarray]]:
        count = 0
        reconnects = 0
        try:
            if not self.open():
                logger.warning("Failed to open stream source: %s", self.source)
                return

            while max_frames is None or count < max_frames:
                assert self._cap is not None
                ok, frame = self._cap.read()
                if not ok:
                    reconnects += 1
                    if reconnects > self.max_reconnects:
                        logger.error("Stream ended or exceeded max reconnects (%s)", self.max_reconnects)
                        break
                    time.sleep(self.reconnect_delay_s)
                    self.open()
                    continue
                reconnects = 0
                count += 1
                yield time.time(), frame
        finally:
            self.close()
