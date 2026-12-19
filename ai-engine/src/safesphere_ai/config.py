"""Environment-driven configuration for the AI engine."""

from __future__ import annotations

import os
from pydantic import BaseModel, Field


class EngineConfig(BaseModel):
    camera_id: str = Field(..., min_length=1)
    rtsp_url: str = Field(..., min_length=1)
    target_fps: float = Field(default=2.0, gt=0.0, le=30.0)
    confidence_threshold: float = Field(default=0.5, ge=0.0, le=1.0)
    backend_event_url: str = Field(default="")
    edge_device_token: str = Field(default="")
    snapshot_dir: str = Field(default="./snapshots")
    dedup_window_seconds: int = Field(default=60, ge=1)

    @classmethod
    def from_env(cls) -> "EngineConfig":
        return cls(
            camera_id=os.environ["CAMERA_ID"],
            rtsp_url=os.environ["RTSP_URL"],
            target_fps=float(os.getenv("TARGET_FPS", "2.0")),
            confidence_threshold=float(os.getenv("CONFIDENCE_THRESHOLD", "0.5")),
            backend_event_url=os.getenv("BACKEND_EVENT_URL", ""),
            edge_device_token=os.getenv("EDGE_DEVICE_TOKEN", ""),
            snapshot_dir=os.getenv("SNAPSHOT_DIR", "./snapshots"),
            dedup_window_seconds=int(os.getenv("DEDUP_WINDOW_SECONDS", "60")),
        )
