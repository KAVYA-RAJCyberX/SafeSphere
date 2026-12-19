"""Outbound HTTPS event uploader with exponential backoff and pre-signed MinIO/S3 PUT."""

from __future__ import annotations

import logging
from pathlib import Path
from typing import Optional
import httpx
from edge_agent.queue_store import EdgeQueueStore

logger = logging.getLogger("safesphere.edge.uploader")


class CloudUploader:
    def __init__(
        self,
        api_base_url: str,
        device_token: str,
        queue: EdgeQueueStore,
        http_client: Optional[httpx.Client] = None,
    ) -> None:
        self.api_base_url = api_base_url.rstrip("/")
        self.device_token = device_token
        self.queue = queue
        self._client = http_client or httpx.Client(timeout=10.0)

    def upload_snapshot_presigned(self, snapshot_path: str | Path, presigned_url: str) -> bool:
        path = Path(snapshot_path)
        if not path.exists():
            return False
        res = self._client.put(
            presigned_url,
            content=path.read_bytes(),
            headers={"Content-Type": "image/jpeg"},
        )
        res.raise_for_status()
        return True

    def flush(self, now_ts: float, limit: int = 50) -> dict:
        """Flushes due events outbound to POST /api/v1/edge/events with idempotency header."""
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
                res = self._client.post(
                    f"{self.api_base_url}/api/v1/edge/events",
                    json=item["payload"],
                    headers=headers,
                )
                if res.status_code in (200, 201, 202):
                    self.queue.mark_delivered(event_id)
                    delivered += 1
                else:
                    self.queue.schedule_retry(event_id, now_ts=now_ts)
                    failed += 1
            except Exception as exc:
                self.queue.schedule_retry(event_id, now_ts=now_ts)
                failed += 1
                logger.warning("Outbound upload failed for event_id=%s: %s", event_id, exc)

        return {"checked": len(due), "delivered": delivered, "failed": failed}
