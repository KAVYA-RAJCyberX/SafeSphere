"""Prompt 4.5: Zone rules engine with backend loading, dwell duration, dedup, and cooldown."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Dict, List, Sequence, Tuple
import httpx
from tracking import Track


@dataclass(frozen=True)
class ZonePolygon:
    name: str
    rule_type: str  # RESTRICTED_AREA | PPE_REQUIRED
    points: List[Tuple[float, float]]


@dataclass(frozen=True)
class ZoneIntrusionEvent:
    camera_id: str
    zone_name: str
    track_id: int
    confidence: float
    bbox: Tuple[float, float, float, float]
    timestamp: float
    dwell_seconds: float
    event_type: str = "ZONE_INTRUSION"
    advisory: bool = True


def point_in_polygon(point: Tuple[float, float], polygon: Sequence[Tuple[float, float]]) -> bool:
    """Ray-casting point-in-polygon with explicit boundary inclusion."""
    x, y = point
    n = len(polygon)
    if n < 3:
        return False

    # Boundary check (edges & vertices)
    for i in range(n):
        x1, y1 = polygon[i]
        x2, y2 = polygon[(i + 1) % n]
        cross = (x - x1) * (y2 - y1) - (y - y1) * (x2 - x1)
        if abs(cross) <= 1e-9:
            if min(x1, x2) - 1e-9 <= x <= max(x1, x2) + 1e-9 and min(y1, y2) - 1e-9 <= y <= max(y1, y2) + 1e-9:
                return True

    inside = False
    j = n - 1
    for i in range(n):
        xi, yi = polygon[i]
        xj, yj = polygon[j]
        if ((yi > y) != (yj > y)) and (x < (xj - xi) * (y - yi) / ((yj - yi) or 1e-12) + xi):
            inside = not inside
        j = i
    return inside


def load_zones_from_backend(api_base_url: str, camera_id: str, bearer_token: str) -> List[ZonePolygon]:
    url = f"{api_base_url.rstrip('/')}/api/v1/cameras/{camera_id}/zones"
    res = httpx.get(url, headers={"Authorization": f"Bearer {bearer_token}"}, timeout=5.0)
    res.raise_for_status()
    zones: List[ZonePolygon] = []
    for item in res.json():
        pts = [(float(p["x"]), float(p["y"])) for p in item.get("polygonPoints", [])]
        if len(pts) >= 3:
            zones.append(ZonePolygon(name=item["name"], rule_type=item["ruleType"], points=pts))
    return zones


class ZoneRulesEngine:
    def __init__(
        self,
        zones: List[ZonePolygon],
        min_dwell_seconds: float = 2.0,
        cooldown_seconds: float = 60.0,
    ) -> None:
        self.zones = zones
        self.min_dwell_seconds = min_dwell_seconds
        self.cooldown_seconds = cooldown_seconds
        self._entered_at: Dict[Tuple[str, str, int], float] = {}
        self._last_emitted: Dict[Tuple[str, str, int], float] = {}

    def evaluate(self, tracks: List[Track], timestamp: float) -> List[ZoneIntrusionEvent]:
        events: List[ZoneIntrusionEvent] = []
        active_keys: set[Tuple[str, str, int]] = set()

        for tr in tracks:
            if tr.label != "person":
                continue
            foot = tr.foot_point()
            for zone in self.zones:
                if zone.rule_type != "RESTRICTED_AREA":
                    continue
                key = (tr.camera_id, zone.name, tr.track_id)
                if not point_in_polygon(foot, zone.points):
                    continue
                active_keys.add(key)
                entered = self._entered_at.setdefault(key, timestamp)
                dwell = timestamp - entered
                last_sent = self._last_emitted.get(key)

                if dwell >= self.min_dwell_seconds and (
                    last_sent is None or (timestamp - last_sent) >= self.cooldown_seconds
                ):
                    self._last_emitted[key] = timestamp
                    events.append(
                        ZoneIntrusionEvent(
                            camera_id=tr.camera_id,
                            zone_name=zone.name,
                            track_id=tr.track_id,
                            confidence=tr.confidence,
                            bbox=tr.bbox,
                            timestamp=timestamp,
                            dwell_seconds=round(dwell, 2),
                        )
                    )

        for key in list(self._entered_at.keys()):
            if key not in active_keys:
                self._entered_at.pop(key, None)
        return events
