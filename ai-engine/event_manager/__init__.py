"""Prompt 4.7: Snapshot writer, JSON serializer, SQLite durable queue, and NATS publisher."""

from __future__ import annotations

import asyncio
import json
import logging
import sqlite3
import uuid
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, List, Optional, Tuple
import cv2
import numpy as np

logger = logging.getLogger("safesphere.event_manager")


class EventManager:
    """Persists annotated snapshots and event JSON into a bounded SQLite queue."""

    NATS_SUBJECT = "events.detected"

    def __init__(
        self,
        output_dir: str | Path = "./output",
        queue_db_path: str | Path | None = None,
        max_queue_size: int = 1000,
    ) -> None:
        self.output_dir = Path(output_dir)
        self.output_dir.mkdir(parents=True, exist_ok=True)
        self.db_path = Path(queue_db_path) if queue_db_path else (self.output_dir / "event_queue.db")
        self.max_queue_size = max(1, max_queue_size)
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(str(self.db_path))
        conn.row_factory = sqlite3.Row
        return conn

    def _init_db(self) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS event_queue (
                    id TEXT PRIMARY KEY,
                    subject TEXT NOT NULL,
                    payload_json TEXT NOT NULL,
                    snapshot_path TEXT,
                    status TEXT NOT NULL DEFAULT 'PENDING',
                    retry_count INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL
                )
                """
            )
            conn.commit()

    def record_event(
        self,
        frame: np.ndarray,
        camera_id: str,
        event_type: str,
        zone_name: str,
        confidence: float,
        bbox: Tuple[float, float, float, float],
        track_id: Optional[int] = None,
        extra: Optional[Dict] = None,
    ) -> dict:
        event_id = str(uuid.uuid4())
        ts = datetime.now(timezone.utc).isoformat()

        snapshot_path = self._save_annotated_snapshot(frame, event_id, event_type, confidence, bbox)
        payload = {
            "event_id": event_id,
            "camera_id": camera_id,
            "type": event_type,
            "zone_name": zone_name,
            "confidence": round(confidence, 4),
            "track_id": track_id,
            "bbox": {
                "x1": round(bbox[0], 4),
                "y1": round(bbox[1], 4),
                "x2": round(bbox[2], 4),
                "y2": round(bbox[3], 4),
            },
            "snapshot_path": str(snapshot_path),
            "timestamp": ts,
            "advisory": True,
        }
        if extra:
            payload.update(extra)

        json_path = self.output_dir / f"{event_id}.json"
        json_path.write_text(json.dumps(payload, indent=2), encoding="utf-8")

        self._enqueue(event_id, payload, str(snapshot_path), ts)
        payload["event_json_path"] = str(json_path)
        return payload

    def _save_annotated_snapshot(
        self,
        frame: np.ndarray,
        event_id: str,
        label: str,
        confidence: float,
        bbox: Tuple[float, float, float, float],
    ) -> Path:
        annotated = frame.copy()
        h, w = annotated.shape[:2]
        x1, y1, x2, y2 = int(bbox[0] * w), int(bbox[1] * h), int(bbox[2] * w), int(bbox[3] * h)
        cv2.rectangle(annotated, (x1, y1), (x2, y2), (0, 0, 255), 2)
        cv2.putText(
            annotated,
            f"{label} {confidence:.2f}",
            (x1, max(18, y1 - 8)),
            cv2.FONT_HERSHEY_SIMPLEX,
            0.6,
            (0, 0, 255),
            2,
        )
        out_path = self.output_dir / f"{event_id}.jpg"
        ok, encoded = cv2.imencode(".jpg", annotated, [cv2.IMWRITE_JPEG_QUALITY, 90])
        if not ok:
            raise RuntimeError("Failed to encode annotated snapshot")
        out_path.write_bytes(encoded.tobytes())
        return out_path

    def _enqueue(self, event_id: str, payload: dict, snapshot_path: str, created_at: str) -> None:
        with self._connect() as conn:
            count = conn.execute("SELECT COUNT(*) FROM event_queue").fetchone()[0]
            if count >= self.max_queue_size:
                # Explicit overflow policy: DROP_OLDEST
                overflow = count - self.max_queue_size + 1
                logger.warning("SQLite queue full (%s/%s); dropping %s oldest event(s)", count, self.max_queue_size, overflow)
                conn.execute(
                    """
                    DELETE FROM event_queue
                    WHERE id IN (
                        SELECT id FROM event_queue ORDER BY created_at ASC LIMIT ?
                    )
                    """,
                    (overflow,),
                )
            conn.execute(
                """
                INSERT INTO event_queue (id, subject, payload_json, snapshot_path, status, retry_count, created_at)
                VALUES (?, ?, ?, ?, 'PENDING', 0, ?)
                """,
                (event_id, self.NATS_SUBJECT, json.dumps(payload), snapshot_path, created_at),
            )
            conn.commit()

    def pending_events(self, limit: int = 50) -> List[dict]:
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT id, subject, payload_json, retry_count FROM event_queue WHERE status='PENDING' ORDER BY created_at ASC LIMIT ?",
                (limit,),
            ).fetchall()
            return [
                {
                    "id": r["id"],
                    "subject": r["subject"],
                    "payload": json.loads(r["payload_json"]),
                    "retry_count": r["retry_count"],
                }
                for r in rows
            ]

    def mark_delivered(self, event_id: str) -> None:
        with self._connect() as conn:
            conn.execute("UPDATE event_queue SET status='DELIVERED' WHERE id=?", (event_id,))
            conn.commit()

    def mark_failed(self, event_id: str) -> None:
        with self._connect() as conn:
            conn.execute(
                "UPDATE event_queue SET retry_count = retry_count + 1 WHERE id=?",
                (event_id,),
            )
            conn.commit()

    async def flush_to_nats(self, nats_url: str) -> int:
        import nats

        pending = self.pending_events()
        if not pending:
            return 0
        nc = await nats.connect(nats_url, connect_timeout=3)
        delivered = 0
        try:
            for item in pending:
                try:
                    await nc.publish(item["subject"], json.dumps(item["payload"]).encode("utf-8"))
                    self.mark_delivered(item["id"])
                    delivered += 1
                except Exception as exc:
                    self.mark_failed(item["id"])
                    logger.warning("NATS publish failed for %s: %s", item["id"], exc)
            await nc.flush()
        finally:
            await nc.close()
        return delivered

    def queue_size(self) -> int:
        with self._connect() as conn:
            return int(conn.execute("SELECT COUNT(*) FROM event_queue").fetchone()[0])
