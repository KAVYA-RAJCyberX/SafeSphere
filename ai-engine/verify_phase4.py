"""End-to-end Phase 4 verification: synthetic walking person enters restricted zone -> JSON + snapshot + NATS."""

from __future__ import annotations

import asyncio
from pathlib import Path
import numpy as np
from event_manager import EventManager
from inference import Detection
from rules_engine import ZonePolygon, ZoneRulesEngine
from tracking import ByteTrackLite


def run_verification(output_dir: str = "./verify_phase4_output", nats_url: str = "nats://localhost:4222") -> dict:
    zones = [
        ZonePolygon(
            name="Restricted Loading Zone",
            rule_type="RESTRICTED_AREA",
            points=[(0.4, 0.2), (0.95, 0.2), (0.95, 0.95), (0.4, 0.95)],
        )
    ]
    tracker = ByteTrackLite(camera_id="cam1")
    rules = ZoneRulesEngine(zones=zones, min_dwell_seconds=2.0, cooldown_seconds=60.0)
    em = EventManager(output_dir=output_dir)

    emitted = []
    # Person walks from left (x=0.1) into restricted zone (x=0.55..0.75) and stays for 3 seconds
    trajectory = [
        (0.0, (0.05, 0.3, 0.20, 0.85)),
        (1.0, (0.25, 0.3, 0.40, 0.85)),
        (2.0, (0.50, 0.3, 0.65, 0.85)),
        (3.5, (0.52, 0.3, 0.67, 0.85)),
        (4.5, (0.54, 0.3, 0.69, 0.85)),
    ]

    for ts, bbox in trajectory:
        frame = np.full((480, 640, 3), 40, dtype=np.uint8)
        dets = [Detection(label="person", confidence=0.93, bbox=bbox)]
        tracks = tracker.update(dets)
        events = rules.evaluate(tracks, timestamp=ts)
        for ev in events:
            saved = em.record_event(
                frame=frame,
                camera_id=ev.camera_id,
                event_type=ev.event_type,
                zone_name=ev.zone_name,
                confidence=ev.confidence,
                bbox=ev.bbox,
                track_id=ev.track_id,
                extra={"dwell_seconds": ev.dwell_seconds},
            )
            emitted.append(saved)

    nats_delivered = 0
    try:
        nats_delivered = asyncio.run(em.flush_to_nats(nats_url))
    except Exception as exc:
        print(f"NATS flush skipped/offline: {exc}")

    return {
        "events_emitted": len(emitted),
        "nats_delivered": nats_delivered,
        "output_dir": str(Path(output_dir).resolve()),
        "sample_event": emitted[0] if emitted else None,
    }


if __name__ == "__main__":
    import json

    result = run_verification()
    print(json.dumps(result, indent=2))
