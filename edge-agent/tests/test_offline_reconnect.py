"""Tests 10-minute offline outage followed by reconnect: zero events lost, zero duplicates."""

from pathlib import Path
import httpx
from edge_agent.queue_store import EdgeQueueStore
from edge_agent.uploader import CloudUploader


def test_offline_ten_minutes_then_reconnect_zero_loss_zero_duplicates(tmp_path: Path) -> None:
    queue = EdgeQueueStore(tmp_path / "edge.db")
    online = {"up": False}
    received_ids: list[str] = []

    def handler(request: httpx.Request) -> httpx.Response:
        if not online["up"]:
            raise httpx.ConnectError("Network unreachable")
        idem = request.headers["Idempotency-Key"]
        received_ids.append(idem)
        return httpx.Response(201, json={"duplicate": False})

    client = httpx.Client(transport=httpx.MockTransport(handler))
    uploader = CloudUploader("https://cloud.safesphere.test", "dev-token", queue, http_client=client)

    t0 = 1_000.0
    # Queue 10 events across a simulated 10-minute (600s) outage, including a duplicate enqueue
    for i in range(10):
        ev_id = f"evt-{i}"
        payload = {"cameraId": "cam1", "type": "ZONE_INTRUSION", "zoneName": "Z1"}
        assert queue.enqueue(ev_id, payload, created_ts=t0 + i * 30) is True
        # Duplicate local delivery is rejected idempotently
        assert queue.enqueue(ev_id, payload, created_ts=t0 + i * 30 + 1) is False

    # While offline at t0 + 300s and t0 + 540s, flushes fail safely and keep events PENDING
    res_offline = uploader.flush(now_ts=t0 + 300)
    assert res_offline["delivered"] == 0
    assert res_offline["failed"] == 10
    assert queue.count_by_status("PENDING") == 10

    # Network comes back at t0 + 600s (10 minutes later)
    online["up"] = True
    res_online = uploader.flush(now_ts=t0 + 600)
    assert res_online["delivered"] == 10
    assert res_online["failed"] == 0
    assert queue.count_by_status("PENDING") == 0
    assert queue.count_by_status("DELIVERED") == 10
    assert len(received_ids) == 10
    assert len(set(received_ids)) == 10
