"""Main outbound-only Edge Agent coordinator (no inbound listening ports)."""

from __future__ import annotations

import logging
import time
from edge_agent.config import EdgeConfig
from edge_agent.heartbeat import collect_heartbeat
from edge_agent.queue_store import EdgeQueueStore
from edge_agent.uploader import CloudUploader

logger = logging.getLogger("safesphere.edge.agent")


class EdgeAgent:
    def __init__(self, config: EdgeConfig) -> None:
        self.config = config
        self.queue = EdgeQueueStore(config.sqlite_queue_path, max_size=config.max_queue_size)
        self.uploader = CloudUploader(config.cloud_api_base_url, config.edge_device_token, self.queue)

    def run_once(self, camera_statuses: list[dict] | None = None) -> dict:
        now = time.time()
        hb = collect_heartbeat(self.config.software_version, camera_statuses or [])
        flush_result = self.uploader.flush(now_ts=now)
        return {"heartbeat": hb, "flush": flush_result}
