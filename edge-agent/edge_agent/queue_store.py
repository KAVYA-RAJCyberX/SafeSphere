"""Durable SQLite queue with idempotent event_id deduplication and retry tracking."""

from __future__ import annotations

import json
import logging
import sqlite3
from pathlib import Path
from typing import List

logger = logging.getLogger("safesphere.edge.queue")


class EdgeQueueStore:
    def __init__(self, db_path: str | Path, max_size: int = 5000) -> None:
        self.db_path = Path(db_path)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self.max_size = max(1, max_size)
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(str(self.db_path))
        conn.row_factory = sqlite3.Row
        return conn

    def _init_db(self) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS outbound_events (
                    event_id TEXT PRIMARY KEY,
                    payload_json TEXT NOT NULL,
                    snapshot_path TEXT,
                    status TEXT NOT NULL DEFAULT 'PENDING',
                    retry_count INTEGER NOT NULL DEFAULT 0,
                    next_attempt_ts REAL NOT NULL DEFAULT 0,
                    created_ts REAL NOT NULL
                )
                """
            )
            conn.commit()

    def enqueue(self, event_id: str, payload: dict, created_ts: float, snapshot_path: str | None = None) -> bool:
        """Inserts event idempotently. Returns False if event_id already exists."""
        with self._connect() as conn:
            exists = conn.execute("SELECT 1 FROM outbound_events WHERE event_id=?", (event_id,)).fetchone()
            if exists:
                return False

            count = conn.execute("SELECT COUNT(*) FROM outbound_events WHERE status='PENDING'").fetchone()[0]
            if count >= self.max_size:
                logger.warning("Edge queue full (%s/%s); dropping oldest pending event", count, self.max_size)
                conn.execute(
                    """
                    DELETE FROM outbound_events
                    WHERE event_id IN (
                        SELECT event_id FROM outbound_events
                        WHERE status='PENDING'
                        ORDER BY created_ts ASC
                        LIMIT 1
                    )
                    """
                )

            conn.execute(
                """
                INSERT INTO outbound_events (event_id, payload_json, snapshot_path, status, retry_count, next_attempt_ts, created_ts)
                VALUES (?, ?, ?, 'PENDING', 0, ?, ?)
                """,
                (event_id, json.dumps(payload), snapshot_path, created_ts, created_ts),
            )
            conn.commit()
            return True

    def due_events(self, now_ts: float, limit: int = 50) -> List[dict]:
        with self._connect() as conn:
            rows = conn.execute(
                """
                SELECT event_id, payload_json, snapshot_path, retry_count
                FROM outbound_events
                WHERE status='PENDING' AND next_attempt_ts <= ?
                ORDER BY created_ts ASC
                LIMIT ?
                """,
                (now_ts, limit),
            ).fetchall()
            return [
                {
                    "event_id": r["event_id"],
                    "payload": json.loads(r["payload_json"]),
                    "snapshot_path": r["snapshot_path"],
                    "retry_count": r["retry_count"],
                }
                for r in rows
            ]

    def mark_delivered(self, event_id: str) -> None:
        with self._connect() as conn:
            conn.execute("UPDATE outbound_events SET status='DELIVERED' WHERE event_id=?", (event_id,))
            conn.commit()

    def schedule_retry(self, event_id: str, now_ts: float, base_backoff_s: float = 2.0, max_backoff_s: float = 60.0) -> float:
        with self._connect() as conn:
            row = conn.execute("SELECT retry_count FROM outbound_events WHERE event_id=?", (event_id,)).fetchone()
            retries = (row["retry_count"] if row else 0) + 1
            delay = min(max_backoff_s, base_backoff_s * (2 ** min(retries - 1, 6)))
            next_ts = now_ts + delay
            conn.execute(
                "UPDATE outbound_events SET retry_count=?, next_attempt_ts=? WHERE event_id=?",
                (retries, next_ts, event_id),
            )
            conn.commit()
            return delay

    def count_by_status(self, status: str) -> int:
        with self._connect() as conn:
            return int(conn.execute("SELECT COUNT(*) FROM outbound_events WHERE status=?", (status,)).fetchone()[0])
