"""End-to-end advisory pipeline: decode -> detect -> track -> rules -> events."""

from __future__ import annotations

from pathlib import Path
from typing import List
import numpy as np
from safesphere_ai.config import EngineConfig
from safesphere_ai.decoder import FrameDecoder
from safesphere_ai.detector import BaseDetector
from safesphere_ai.event_emitter import EventEmitter
from safesphere_ai.models import SafetyEvent, ZoneConfig
from safesphere_ai.rules import RuleEngine
from safesphere_ai.tracker import IoUTracker


class AnalyticsPipeline:
    def __init__(
        self,
        config: EngineConfig,
        detector: BaseDetector,
        zones: List[ZoneConfig],
    ) -> None:
        self.config = config
        self.decoder = FrameDecoder(target_fps=config.target_fps)
        self.detector = detector
        self.tracker = IoUTracker()
        self.rules = RuleEngine(
            camera_id=config.camera_id,
            confidence_threshold=config.confidence_threshold,
        )
        self.emitter = EventEmitter(
            backend_event_url=config.backend_event_url,
            edge_device_token=config.edge_device_token,
            dedup_window_seconds=config.dedup_window_seconds,
        )
        self.zones = zones

    def process_frame(self, frame: np.ndarray, timestamp: float) -> List[SafetyEvent]:
        if not self.decoder.should_process(timestamp):
            return []
        resized = self.decoder.resize(frame)
        detections = self.detector.detect(resized)
        tracks = self.tracker.update(detections)
        raw_events = self.rules.evaluate(tracks, self.zones)
        if not raw_events:
            return []

        unique_events = self.emitter.filter_duplicates(raw_events, now=timestamp)
        if unique_events and self.config.snapshot_dir:
            snap_path = Path(self.config.snapshot_dir) / f"{self.config.camera_id}-{int(timestamp)}.jpg"
            saved_path = self.decoder.save_snapshot(resized, snap_path)
            for evt in unique_events:
                evt.evidence_path = saved_path
        return unique_events
