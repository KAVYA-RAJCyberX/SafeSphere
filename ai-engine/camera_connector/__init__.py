"""Prompt 4.1: Non-blocking RTSP (TCP) camera worker with exponential backoff."""

from __future__ import annotations

import logging
import os
import threading
import time
from enum import Enum
from typing import Optional
import cv2
import numpy as np


class CameraStatus(str, Enum):
    CONNECTED = "CONNECTED"
    RECONNECTING = "RECONNECTING"
    OFFLINE = "OFFLINE"


class CameraConnector:
    def __init__(
        self,
        camera_id: str,
        rtsp_url: str,
        target_fps: float = 2.0,
        initial_backoff_s: float = 1.0,
        max_backoff_s: float = 60.0,
        logger: Optional[logging.Logger] = None,
    ) -> None:
        self.camera_id = camera_id
        self.rtsp_url = rtsp_url
        self.target_fps = max(0.1, target_fps)
        self.min_interval = 1.0 / self.target_fps
        self.initial_backoff_s = initial_backoff_s
        self.max_backoff_s = max_backoff_s
        self.logger = logger or logging.getLogger("safesphere.camera_connector")

        self.status: CameraStatus = CameraStatus.OFFLINE
        self.last_frame_time: Optional[float] = None
        self.frames_processed: int = 0
        self.reconnect_count: int = 0

        self._lock = threading.Lock()
        self._latest_frame: Optional[np.ndarray] = None
        self._latest_ts: Optional[float] = None
        self._stop_event = threading.Event()
        self._thread: Optional[threading.Thread] = None

    def start(self) -> None:
        if self._thread and self._thread.is_alive():
            return
        self._stop_event.clear()
        self._thread = threading.Thread(target=self._run, name=f"cam-{self.camera_id}", daemon=True)
        self._thread.start()

    def stop(self, timeout: float = 5.0) -> None:
        self._stop_event.set()
        if self._thread:
            self._thread.join(timeout=timeout)
        self.status = CameraStatus.OFFLINE

    def get_latest_frame(self) -> tuple[Optional[float], Optional[np.ndarray]]:
        """Always returns the newest frame (drops old frames, never blocks)."""
        with self._lock:
            if self._latest_frame is None:
                return None, None
            frame = self._latest_frame
            ts = self._latest_ts
            self._latest_frame = None
            return ts, frame

    def _open_capture(self) -> cv2.VideoCapture:
        if self.rtsp_url.lower().startswith(("rtsp://", "rtsps://")):
            os.environ["OPENCV_FFMPEG_CAPTURE_OPTIONS"] = "rtsp_transport;tcp"
        return cv2.VideoCapture(self.rtsp_url, cv2.CAP_FFMPEG) if self.rtsp_url.lower().startswith(("rtsp://", "rtsps://")) else cv2.VideoCapture(self.rtsp_url)

    def _run(self) -> None:
        backoff = self.initial_backoff_s
        last_kept = 0.0
        cap: Optional[cv2.VideoCapture] = None

        try:
            while not self._stop_event.is_set():
                if cap is None or not cap.isOpened():
                    self.status = CameraStatus.RECONNECTING
                    cap = self._open_capture()
                    if not cap.isOpened():
                        self.reconnect_count += 1
                        self.logger.warning(
                            f"camera={self.camera_id} status={self.status.value} retry_in={backoff:.1f}s"
                        )
                        cap.release()
                        cap = None
                        self._stop_event.wait(backoff)
                        backoff = min(self.max_backoff_s, backoff * 2.0)
                        continue
                    self.status = CameraStatus.CONNECTED
                    backoff = self.initial_backoff_s
                    self.logger.info(f"camera={self.camera_id} status=CONNECTED")

                ok, frame = cap.read()
                if not ok:
                    self.status = CameraStatus.RECONNECTING
                    self.reconnect_count += 1
                    cap.release()
                    cap = None
                    self.logger.warning(
                        f"camera={self.camera_id} stream_lost status=RECONNECTING retry_in={backoff:.1f}s"
                    )
                    self._stop_event.wait(backoff)
                    backoff = min(self.max_backoff_s, backoff * 2.0)
                    continue

                now = time.time()
                self.status = CameraStatus.CONNECTED
                self.last_frame_time = now
                if now - last_kept >= self.min_interval:
                    last_kept = now
                    with self._lock:
                        self._latest_frame = frame
                        self._latest_ts = now
                        self.frames_processed += 1
        finally:
            if cap is not None:
                cap.release()
            self.status = CameraStatus.OFFLINE
