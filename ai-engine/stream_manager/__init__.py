"""Prompt 4.1: YAML-driven multi-camera StreamManager."""

from __future__ import annotations

from pathlib import Path
from typing import Dict, List
import yaml
from camera_connector import CameraConnector, CameraStatus


class StreamManager:
    def __init__(self, config_path: str | Path) -> None:
        self.config_path = Path(config_path)
        self.connectors: Dict[str, CameraConnector] = {}
        self._load()

    def _load(self) -> None:
        raw = yaml.safe_load(self.config_path.read_text(encoding="utf-8")) or {}
        for entry in raw.get("cameras", []):
            if not entry.get("enabled", True):
                continue
            cam_id = entry["camera_id"]
            self.connectors[cam_id] = CameraConnector(
                camera_id=cam_id,
                rtsp_url=entry["rtsp_url"],
                target_fps=float(entry.get("target_fps", 2.0)),
                max_backoff_s=float(entry.get("max_reconnect_seconds", 60.0)),
            )

    def start_all(self) -> None:
        for connector in self.connectors.values():
            connector.start()

    def stop_all(self) -> None:
        for connector in self.connectors.values():
            connector.stop()

    def statuses(self) -> List[dict]:
        return [
            {
                "camera_id": c.camera_id,
                "status": c.status.value,
                "last_frame_time": c.last_frame_time,
                "frames_processed": c.frames_processed,
                "reconnect_count": c.reconnect_count,
            }
            for c in self.connectors.values()
        ]
