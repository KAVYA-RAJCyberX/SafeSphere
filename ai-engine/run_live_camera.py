"""Live camera runner: reads USB/RTSP/video -> HOG person detector -> ByteTrackLite -> ZoneRulesEngine -> backend POST /api/v1/edge/events.

Usage (PowerShell):
  $env:PYTHONPATH = "."
  $env:CAMERA_ID = "<camera-uuid-from-dashboard>"
  $env:EDGE_DEVICE_TOKEN = "<token-from-edge-device-registration>"
  .\\ai-engine\\.venv\\Scripts\\python.exe ai-engine\\run_live_camera.py --source 0
"""

from __future__ import annotations

import argparse
import asyncio
import json
import os
import time
from datetime import datetime, timezone
import cv2
import httpx
from event_manager import EventManager
from inference import OpenCVHogPersonDetector
from rules_engine import ZonePolygon, ZoneRulesEngine
from tracking import ByteTrackLite


def parse_source(source: str):
    if source.startswith("usb://"):
        return int(source.replace("usb://", "", 1))
    if source.isdigit():
        return int(source)
    return source


def main() -> None:
    parser = argparse.ArgumentParser(description="SafeSphere AI live camera detector")
    parser.add_argument("--source", default="0", help="Camera index (0), usb://0, rtsp://..., or video path")
    parser.add_argument("--camera-id", default=os.getenv("CAMERA_ID", ""), help="Backend camera UUID")
    parser.add_argument("--backend-url", default=os.getenv("BACKEND_EVENT_URL", "http://localhost:8081/api/v1/edge/events"))
    parser.add_argument("--edge-token", default=os.getenv("EDGE_DEVICE_TOKEN", ""))
    parser.add_argument("--nats-url", default=os.getenv("NATS_URL", "nats://localhost:4222"))
    parser.add_argument("--fps", type=float, default=2.0)
    parser.add_argument("--dwell", type=float, default=2.0, help="Seconds inside zone before alert")
    parser.add_argument("--max-frames", type=int, default=0, help="0 = run continuously")
    parser.add_argument("--output-dir", default="./live_output")
    args = parser.parse_args()

    src = parse_source(args.source)
    cap = cv2.VideoCapture(src)
    if not cap.isOpened():
        raise SystemExit(f"Could not open camera source: {args.source}")

    detector = OpenCVHogPersonDetector(confidence_threshold=0.25)
    tracker = ByteTrackLite(camera_id=args.camera_id or str(src))
    # Default full-frame restricted zone for immediate live testing
    zones = [
        ZonePolygon(
            name="Restricted Zone A",
            rule_type="RESTRICTED_AREA",
            points=[(0.15, 0.10), (0.85, 0.10), (0.85, 0.95), (0.15, 0.95)],
        )
    ]
    rules = ZoneRulesEngine(zones=zones, min_dwell_seconds=args.dwell, cooldown_seconds=30.0)
    em = EventManager(output_dir=args.output_dir)

    print(f"Connected to source={args.source}. Press Ctrl+C to stop.")
    min_interval = 1.0 / max(0.2, args.fps)
    last_proc = 0.0
    processed = 0

    try:
        while True:
            ok, frame = cap.read()
            if not ok:
                print("Stream ended or frame read failed.")
                break
            now = time.time()
            if now - last_proc < min_interval:
                continue
            last_proc = now
            processed += 1

            resized = cv2.resize(frame, (640, 480))
            dets = detector.detect(resized)
            tracks = tracker.update(dets)
            events = rules.evaluate(tracks, timestamp=now)

            print(f"[frame {processed}] persons_detected={len(dets)} active_tracks={len(tracks)} new_events={len(events)}")

            for ev in events:
                saved = em.record_event(
                    frame=resized,
                    camera_id=ev.camera_id,
                    event_type=ev.event_type,
                    zone_name=ev.zone_name,
                    confidence=ev.confidence,
                    bbox=ev.bbox,
                    track_id=ev.track_id,
                    extra={"dwell_seconds": ev.dwell_seconds},
                )
                print("EVENT_CREATED:", json.dumps(saved))

                if args.edge_token and args.camera_id:
                    payload = {
                        "cameraId": args.camera_id,
                        "type": ev.event_type,
                        "zoneName": ev.zone_name,
                        "confidence": round(min(1.0, max(0.0, ev.confidence)), 4),
                        "timestamp": datetime.now(timezone.utc).isoformat(),
                        "bbox": {
                            "x": round(ev.bbox[0], 4),
                            "y": round(ev.bbox[1], 4),
                            "w": round(max(0.0, ev.bbox[2] - ev.bbox[0]), 4),
                            "h": round(max(0.0, ev.bbox[3] - ev.bbox[1]), 4),
                        },
                        "evidencePath": saved["snapshot_path"],
                    }
                    try:
                        r = httpx.post(
                            args.backend_url,
                            json=payload,
                            headers={"X-Edge-Device-Token": args.edge_token},
                            timeout=5.0,
                        )
                        print(f"BACKEND_POST status={r.status_code} body={r.text}")
                    except Exception as exc:
                        print(f"BACKEND_POST_FAILED: {exc}")

                if args.nats_url:
                    try:
                        asyncio.run(em.flush_to_nats(args.nats_url))
                    except Exception as exc:
                        print(f"NATS_FLUSH_SKIPPED: {exc}")

            if args.max_frames > 0 and processed >= args.max_frames:
                break
    finally:
        cap.release()


if __name__ == "__main__":
    main()
