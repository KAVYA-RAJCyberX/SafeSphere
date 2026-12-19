"""Subscribes to local NATS events.detected and persists them into EdgeQueueStore."""

from __future__ import annotations

import json
import time
from edge_agent.queue_store import EdgeQueueStore


async def consume_events_once(nats_url: str, queue: EdgeQueueStore, subject: str = "events.detected", timeout_s: float = 2.0) -> int:
    import nats
    from nats.errors import TimeoutError as NatsTimeoutError

    nc = await nats.connect(nats_url, connect_timeout=3)
    ingested = 0
    try:
        sub = await nc.subscribe(subject)
        try:
            while True:
                msg = await sub.next_msg(timeout=timeout_s)
                payload = json.loads(msg.data.decode("utf-8"))
                event_id = payload["event_id"]
                if queue.enqueue(event_id, payload, created_ts=time.time(), snapshot_path=payload.get("snapshot_path")):
                    ingested += 1
        except (TimeoutError, NatsTimeoutError):
            pass
    finally:
        await nc.close()
    return ingested
