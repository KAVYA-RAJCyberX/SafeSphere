"""Environment-driven edge agent configuration."""

from __future__ import annotations

import os
from dataclasses import dataclass


@dataclass(frozen=True)
class EdgeConfig:
    cloud_api_base_url: str
    edge_device_token: str
    local_nats_url: str = "nats://localhost:4222"
    sqlite_queue_path: str = "./edge_queue.db"
    heartbeat_interval_seconds: int = 30
    licence_public_key_b64: str = ""
    software_version: str = "0.1.0"
    max_queue_size: int = 5000

    @classmethod
    def from_env(cls) -> "EdgeConfig":
        return cls(
            cloud_api_base_url=os.environ["CLOUD_API_BASE_URL"].rstrip("/"),
            edge_device_token=os.environ["EDGE_DEVICE_TOKEN"],
            local_nats_url=os.getenv("LOCAL_NATS_URL", "nats://localhost:4222"),
            sqlite_queue_path=os.getenv("SQLITE_QUEUE_PATH", "./edge_queue.db"),
            heartbeat_interval_seconds=int(os.getenv("HEARTBEAT_INTERVAL_SECONDS", "30")),
            licence_public_key_b64=os.getenv("LICENCE_PUBLIC_KEY_B64", ""),
            software_version=os.getenv("SOFTWARE_VERSION", "0.1.0"),
        )
