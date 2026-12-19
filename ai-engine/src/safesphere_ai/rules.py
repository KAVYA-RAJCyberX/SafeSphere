"""Rule engine mapping tracked detections + zone polygons into advisory SafetyEvents."""

from __future__ import annotations

from typing import List
from safesphere_ai.geometry import point_in_polygon
from safesphere_ai.models import RuleType, SafetyEvent, TrackedObject, ZoneConfig

PPE_VIOLATION_LABELS = {"no_helmet", "no_vest", "no_ppe"}
FIRE_SMOKE_LABELS = {"fire", "smoke"}
VEHICLE_LABELS = {"forklift", "truck", "vehicle"}


class RuleEngine:
    def __init__(self, camera_id: str, confidence_threshold: float = 0.5) -> None:
        self.camera_id = camera_id
        self.confidence_threshold = confidence_threshold

    def evaluate(
        self,
        tracks: List[TrackedObject],
        zones: List[ZoneConfig],
        evidence_path: str | None = None,
    ) -> List[SafetyEvent]:
        events: List[SafetyEvent] = []
        for track in tracks:
            if track.confidence < self.confidence_threshold:
                continue

            label = track.label.lower()
            anchor = track.bbox.bottom_center()

            for zone in zones:
                if not point_in_polygon(anchor, zone.polygon):
                    continue

                if zone.rule_type == RuleType.RESTRICTED_AREA and label == "person":
                    events.append(self._event(track, "RESTRICTED_AREA", zone.name, evidence_path))
                elif zone.rule_type == RuleType.PPE_REQUIRED and label in PPE_VIOLATION_LABELS:
                    events.append(self._event(track, "PPE", zone.name, evidence_path))
                elif zone.rule_type == RuleType.FIRE_SMOKE and label in FIRE_SMOKE_LABELS:
                    events.append(self._event(track, "FIRE_SMOKE", zone.name, evidence_path))
                elif zone.rule_type == RuleType.VEHICLE and label in VEHICLE_LABELS:
                    events.append(self._event(track, "VEHICLE", zone.name, evidence_path))

        return events

    def _event(
        self,
        track: TrackedObject,
        event_type: str,
        zone_name: str,
        evidence_path: str | None,
    ) -> SafetyEvent:
        return SafetyEvent(
            camera_id=self.camera_id,
            type=event_type,
            zone_name=zone_name,
            confidence=track.confidence,
            bbox=track.bbox.to_api_dict(),
            track_id=track.track_id,
            evidence_path=evidence_path,
        )
