"""Event deduplication and outbound HTTP delivery to the SafeSphere backend."""

from __future__ import annotations

import logging
import time
from typing import Dict, List, Tuple
import httpx
from safesphere_ai.models import SafetyEvent

logger = logging.getLogger(__name__)


class EventEmitter:
    def __init__(
        self,
        backend_event_url: str = "",
        edge_device_token: str = "",
        dedup_window_seconds: int = 60,
    ) -> None:
        self.backend_event_url = backend_event_url
        self.edge_device_token = edge_device_token
        self.dedup_window_seconds = dedup_window_seconds
        self._last_sent: Dict[Tuple[str, str, str], float] = {}

    def filter_duplicates(self, events: List[SafetyEvent], now: float | None = None) -> List[SafetyEvent]:
        ts = now if now is not None else time.time()
        unique: List[SafetyEvent] = []
        for event in events:
            key = (event.camera_id, event.type, event.zone_name)
            prev = self._last_sent.get(key)
            if prev is not None and (ts - prev) < self.dedup_window_seconds:
                continue
            self._last_sent[key] = ts
            unique.append(event)
        return unique

    def emit(self, events: List[SafetyEvent], now: float | None = None) -> List[SafetyEvent]:
        emitted = self.filter_duplicates(events, now=now)
        if not self.backend_event_url or not self.edge_device_token:
            return emitted

        headers = {"X-Edge-Device-Token": self.edge_device_token}
        with httpx.Client(timeout=5.0) as client:
            for event in emitted:
                try:
                    res = client.post(
                        self.backend_event_url,
                        json=event.to_backend_payload(),
                        headers=headers,
                    )
                    res.raise_for_status()
                except Exception as exc:
                    logger.warning("Failed to deliver event (%s): %s", event.type, exc)
        return emitted
