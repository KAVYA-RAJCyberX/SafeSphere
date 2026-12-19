"""Continuous AI Engine daemon service.

Loads camera config from YAML/env (or backend /api/v1/edge/config), connects via CameraConnector,
decodes frames, runs configured detector (reporting explicit model states), tracks objects,
evaluates zone rules, saves snapshots, publishes events to NATS events.detected, and logs FPS/health.
"""

from __future__ import annotations

import asyncio
import json
import logging
import os
import signal
import time
from enum import Enum
from pathlib import Path
from typing import Dict, List, Optional
import cv2
import httpx
import yaml
from camera_connector import CameraConnector
from camera_connector.logging_utils import configure_json_logging
from event_manager import EventManager
from inference import Detector, InferenceConfig, OnnxPersonDetector, OpenCVHogPersonDetector
from rules_engine import ZonePolygon, ZoneRulesEngine
from tracking import ByteTrackLite


class ModelState(str, Enum):
    READY = "READY"
    MODEL_NOT_CONFIGURED = "MODEL_NOT_CONFIGURED"
    MODEL_LOAD_FAILED = "MODEL_LOAD_FAILED"
    MODEL_INCOMPATIBLE = "MODEL_INCOMPATIBLE"
    VALIDATION_REQUIRED = "VALIDATION_REQUIRED"


def load_person_detector(model_path: str | None, conf: float, device: str) -> tuple[Optional[Detector], ModelState]:
    if model_path:
        path = Path(model_path)
        if not path.exists():
            return None, ModelState.MODEL_NOT_CONFIGURED
        try:
            return OnnxPersonDetector(InferenceConfig(model_path=str(path), confidence_threshold=conf, device=device)), ModelState.READY
        except Exception:
            return None, ModelState.MODEL_LOAD_FAILED
    # Built-in Apache-2.0 OpenCV HOG baseline (explicitly marked VALIDATION_REQUIRED)
    return OpenCVHogPersonDetector(confidence_threshold=max(0.25, conf)), ModelState.VALIDATION_REQUIRED


def fetch_edge_zones(api_base: str, edge_token: str) -> Dict[str, List[ZonePolygon]]:
    if not api_base or not edge_token:
        return {}
    res = httpx.get(
        f"{api_base.rstrip('/')}/api/v1/edge/config",
        headers={"X-Edge-Device-Token": edge_token},
        timeout=5.0,
    )
    res.raise_for_status()
    by_cam: Dict[str, List[ZonePolygon]] = {}
    for cam in res.json().get("cameras", []):
        zones: List[ZonePolygon] = []
        for z in cam.get("zones", []):
            pts = [(float(p["x"]), float(p["y"])) for p in z.get("polygonPoints", [])]
            if len(pts) >= 3:
                zones.append(ZonePolygon(name=z["name"], rule_type=z["ruleType"], points=pts))
        by_cam[cam["id"]] = zones
    return by_cam


def run_service() -> None:
    logger = configure_json_logging(logging.INFO)
    config_file = os.getenv("CAMERAS_CONFIG", "cameras.yaml")
    backend_url = os.getenv("BACKEND_API_BASE_URL", "")
    edge_token = os.getenv("EDGE_DEVICE_TOKEN", "")
    nats_url = os.getenv("NATS_URL", "nats://localhost:4222")
    output_dir = os.getenv("OUTPUT_DIR", "./service_output")
    model_path = os.getenv("PERSON_MODEL_PATH", "") or None
    conf = float(os.getenv("CONFIDENCE_THRESHOLD", "0.5"))
    device = os.getenv("INFERENCE_DEVICE", "cpu")
    health_interval = float(os.getenv("HEALTH_LOG_INTERVAL_S", "15"))

    detector, person_state = load_person_detector(model_path, conf, device)
    model_states = {
        "person": person_state.value,
        "helmet": ModelState.MODEL_NOT_CONFIGURED.value,
        "safety_vest": ModelState.MODEL_NOT_CONFIGURED.value,
        "fire": ModelState.MODEL_NOT_CONFIGURED.value,
        "smoke": ModelState.MODEL_NOT_CONFIGURED.value,
        "vehicle": ModelState.MODEL_NOT_CONFIGURED.value,
    }
    logger.info(f"model_states={json.dumps(model_states)}")

    zones_by_cam: Dict[str, List[ZonePolygon]] = {}
    try:
        zones_by_cam = fetch_edge_zones(backend_url, edge_token)
    except Exception as exc:
        logger.warning(f"edge_config_fetch_failed={exc}")

    cameras_raw: List[dict] = []
    if Path(config_file).exists():
        data = yaml.safe_load(Path(config_file).read_text(encoding="utf-8")) or {}
        cameras_raw = [c for c in data.get("cameras", []) if c.get("enabled", True)]
    elif os.getenv("RTSP_URL") and os.getenv("CAMERA_ID"):
        cameras_raw = [
            {
                "camera_id": os.environ["CAMERA_ID"],
                "rtsp_url": os.environ["RTSP_URL"],
                "target_fps": float(os.getenv("TARGET_FPS", "2.0")),
            }
        ]

    connectors: Dict[str, CameraConnector] = {}
    trackers: Dict[str, ByteTrackLite] = {}
    rules_map: Dict[str, ZoneRulesEngine] = {}
    for entry in cameras_raw:
        cid = entry["camera_id"]
        conn = CameraConnector(
            camera_id=cid,
            rtsp_url=entry["rtsp_url"],
            target_fps=float(entry.get("target_fps", 2.0)),
            max_backoff_s=float(entry.get("max_reconnect_seconds", 60.0)),
            logger=logger,
        )
        connectors[cid] = conn
        trackers[cid] = ByteTrackLite(camera_id=cid)
        cam_zones = zones_by_cam.get(cid, [])
        rules_map[cid] = ZoneRulesEngine(zones=cam_zones, min_dwell_seconds=2.0, cooldown_seconds=60.0)
        conn.start()

    em = EventManager(output_dir=output_dir)
    stopping = False

    def _handle_stop(signum, frame):
        nonlocal stopping
        stopping = True

    signal.signal(signal.SIGINT, _handle_stop)
    signal.signal(signal.SIGTERM, _handle_stop)

    logger.info(f"ai_engine_started cameras={len(connectors)} nats_url={nats_url}")
    last_health = time.time()

    try:
        while not stopping:
            any_frame = False
            for cid, conn in connectors.items():
                ts, frame = conn.get_latest_frame()
                if frame is None or ts is None or detector is None:
                    continue
                any_frame = True
                t0 = time.perf_counter()
                resized = cv2.resize(frame, (640, 480))
                dets = detector.detect(resized)
                infer_ms = (time.perf_counter() - t0) * 1000.0
                tracks = trackers[cid].update(dets)
                events = rules_map[cid].evaluate(tracks, timestamp=ts)

                for ev in events:
                    em.record_event(
                        frame=resized,
                        camera_id=ev.camera_id,
                        event_type=ev.event_type,
                        zone_name=ev.zone_name,
                        confidence=ev.confidence,
                        bbox=ev.bbox,
                        track_id=ev.track_id,
                        extra={"dwell_seconds": ev.dwell_seconds, "model_state": person_state.value},
                    )
                if events:
                    try:
                        asyncio.run(em.flush_to_nats(nats_url))
                    except Exception as exc:
                        logger.warning(f"nats_flush_failed={exc}")

                logger.debug(f"camera={cid} infer_ms={infer_ms:.1f} dets={len(dets)} events={len(events)}")

            now = time.time()
            if now - last_health >= health_interval:
                last_health = now
                statuses = [
                    {
                        "camera_id": c.camera_id,
                        "status": c.status.value,
                        "frames_processed": c.frames_processed,
                        "reconnects": c.reconnect_count,
                        "last_frame_time": c.last_frame_time,
                    }
                    for c in connectors.values()
                ]
                logger.info(f"health={json.dumps({'cameras': statuses, 'models': model_states})}")

            if not any_frame:
                time.sleep(0.1)
    finally:
        for conn in connectors.values():
            conn.stop()
        logger.info("ai_engine_stopped")


if __name__ == "__main__":
    run_service()
