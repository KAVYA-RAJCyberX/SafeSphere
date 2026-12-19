"""Payload translation and continuous outbound-only Edge Agent service loop."""

from __future__ import annotations

import asyncio
import json
import logging
import os
import signal
import time
from typing import Dict
import httpx
from edge_agent.heartbeat import collect_heartbeat
from edge_agent.nats_consumer import consume_events_once
from edge_agent.queue_store import EdgeQueueStore
from edge_agent.uploader import CloudUploader

logger = logging.getLogger("safesphere.edge.service")


def translate_event_payload(raw: dict) -> dict:
    """Translates AI Engine snake_case event JSON into backend camelCase EdgeEventRequest."""
    if "cameraId" in raw and "zoneName" in raw:
        return raw

    bbox_in: Dict = raw.get("bbox", {})
    if "x1" in bbox_in and "x2" in bbox_in:
        x1 = float(bbox_in.get("x1", 0.0))
        y1 = float(bbox_in.get("y1", 0.0))
        x2 = float(bbox_in.get("x2", 0.0))
        y2 = float(bbox_in.get("y2", 0.0))
        bbox_out = {
            "x": round(x1, 4),
            "y": round(y1, 4),
            "w": round(max(0.0, x2 - x1), 4),
            "h": round(max(0.0, y2 - y1), 4),
        }
    else:
        bbox_out = {
            "x": float(bbox_in.get("x", 0.0)),
            "y": float(bbox_in.get("y", 0.0)),
            "w": float(bbox_in.get("w", 0.0)),
            "h": float(bbox_in.get("h", 0.0)),
        }

    return {
        "cameraId": raw["camera_id"],
        "type": raw["type"],
        "zoneName": raw["zone_name"],
        "confidence": float(raw["confidence"]),
        "timestamp": raw["timestamp"],
        "bbox": bbox_out,
        "evidencePath": raw.get("snapshot_path") or raw.get("evidencePath"),
    }


class TranslatedCloudUploader(CloudUploader):
    """CloudUploader that translates snake_case AI events before POSTing to /api/v1/edge/events."""

    def flush(self, now_ts: float, limit: int = 50) -> dict:
        due = self.queue.due_events(now_ts=now_ts, limit=limit)
        delivered = 0
        failed = 0
        for item in due:
            event_id = item["event_id"]
            headers = {
                "X-Edge-Device-Token": self.device_token,
                "Idempotency-Key": event_id,
            }
            try:
                api_payload = translate_event_payload(item["payload"])
                res = self._client.post(
                    f"{self.api_base_url}/api/v1/edge/events",
                    json=api_payload,
                    headers=headers,
                )
                if res.status_code in (200, 201, 202):
                    self.queue.mark_delivered(event_id)
                    delivered += 1
                else:
                    self.queue.schedule_retry(event_id, now_ts=now_ts)
                    failed += 1
                    logger.warning("Upload rejected (%s) for %s: %s", res.status_code, event_id, res.text)
            except Exception as exc:
                self.queue.schedule_retry(event_id, now_ts=now_ts)
                failed += 1
                logger.warning("Upload error for %s: %s", event_id, exc)
        return {"checked": len(due), "delivered": delivered, "failed": failed}


def send_heartbeat(api_base: str, device_token: str, version: str) -> bool:
    hb = collect_heartbeat(version, [])
    try:
        res = httpx.post(
            f"{api_base.rstrip('/')}/api/v1/edge/heartbeat",
            json={
                "softwareVersion": version,
                "cpuPercent": hb["cpu_percent"],
                "ramPercent": hb["ram_percent"],
                "diskPercent": hb["disk_percent"],
                "gpuPercent": hb["gpu_percent"],
            },
            headers={"X-Edge-Device-Token": device_token},
            timeout=5.0,
        )
        return res.status_code == 200
    except Exception as exc:
        logger.warning("Heartbeat failed: %s", exc)
        return False


def pull_edge_config(api_base: str, device_token: str) -> dict | None:
    try:
        res = httpx.get(
            f"{api_base.rstrip('/')}/api/v1/edge/config",
            headers={"X-Edge-Device-Token": device_token},
            timeout=5.0,
        )
        if res.status_code == 200:
            return res.json()
        logger.warning("Config pull returned %s", res.status_code)
    except Exception as exc:
        logger.warning("Config pull failed: %s", exc)
    return None


def main() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
    api_base = os.environ["CLOUD_API_BASE_URL"].rstrip("/")
    device_token = os.environ["EDGE_DEVICE_TOKEN"]
    nats_url = os.getenv("LOCAL_NATS_URL", "nats://localhost:4222")
    db_path = os.getenv("SQLITE_QUEUE_PATH", "./edge_queue.db")
    version = os.getenv("SOFTWARE_VERSION", "0.1.0")
    hb_interval = float(os.getenv("HEARTBEAT_INTERVAL_SECONDS", "30"))

    queue = EdgeQueueStore(db_path)
    uploader = TranslatedCloudUploader(api_base, device_token, queue)

    stopping = False

    def _stop(signum, frame):
        nonlocal stopping
        stopping = True

    signal.signal(signal.SIGINT, _stop)
    signal.signal(signal.SIGTERM, _stop)

    logger.info("edge_agent_started outbound_only=true api=%s nats=%s", api_base, nats_url)
    last_hb = 0.0

    while not stopping:
        try:
            asyncio.run(consume_events_once(nats_url, queue, timeout_s=1.0))
        except Exception as exc:
            logger.debug("NATS poll skipped: %s", exc)

        now = time.time()
        uploader.flush(now_ts=now)

        if now - last_hb >= hb_interval:
            last_hb = now
            ok = send_heartbeat(api_base, device_token, version)
            cfg = pull_edge_config(api_base, device_token)
            cam_count = len(cfg.get("cameras", [])) if cfg else -1
            logger.info("heartbeat_ok=%s cameras_synced=%s pending=%s", ok, cam_count, queue.count_by_status("PENDING"))

        time.sleep(1.0)

    logger.info("edge_agent_stopped")


if __name__ == "__main__":
    main()
