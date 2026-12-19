"""Shared data models for frames, detections, tracks, zones, and safety events."""

from __future__ import annotations

from datetime import datetime, timezone
from enum import Enum
from typing import Dict, List, Optional, Tuple
from pydantic import BaseModel, Field


class RuleType(str, Enum):
    RESTRICTED_AREA = "RESTRICTED_AREA"
    PPE_REQUIRED = "PPE_REQUIRED"
    FIRE_SMOKE = "FIRE_SMOKE"
    VEHICLE = "VEHICLE"


class BoundingBox(BaseModel):
    """Normalized bounding box [0..1] in image space."""

    x1: float = Field(..., ge=0.0, le=1.0)
    y1: float = Field(..., ge=0.0, le=1.0)
    x2: float = Field(..., ge=0.0, le=1.0)
    y2: float = Field(..., ge=0.0, le=1.0)

    def bottom_center(self) -> Tuple[float, float]:
        return ((self.x1 + self.x2) / 2.0, self.y2)

    def to_api_dict(self) -> Dict[str, float]:
        return {
            "x": round(self.x1, 4),
            "y": round(self.y1, 4),
            "w": round(max(0.0, self.x2 - self.x1), 4),
            "h": round(max(0.0, self.y2 - self.y1), 4),
        }


class Detection(BaseModel):
    label: str
    confidence: float = Field(..., ge=0.0, le=1.0)
    bbox: BoundingBox


class TrackedObject(BaseModel):
    track_id: int
    label: str
    confidence: float
    bbox: BoundingBox
    missed_frames: int = 0


class ZoneConfig(BaseModel):
    name: str
    rule_type: RuleType
    polygon: List[Tuple[float, float]] = Field(..., min_length=3)


class SafetyEvent(BaseModel):
    camera_id: str
    type: str
    zone_name: str
    confidence: float = Field(..., ge=0.0, le=1.0)
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    bbox: Dict[str, float]
    track_id: Optional[int] = None
    evidence_path: Optional[str] = None

    def to_backend_payload(self) -> dict:
        return {
            "cameraId": self.camera_id,
            "type": self.type,
            "zoneName": self.zone_name,
            "confidence": round(self.confidence, 4),
            "timestamp": self.timestamp.isoformat(),
            "bbox": self.bbox,
            "evidencePath": self.evidence_path,
        }
