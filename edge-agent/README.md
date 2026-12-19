# SafeSphere Edge Agent

Outbound-only Python service installed at the customer factory/warehouse. Opens **zero inbound ports**.

## Modules (`edge_agent/`)
- `config.py`: Environment-driven configuration.
- `queue_store.py`: Durable SQLite queue with idempotent `event_id` deduplication and exponential backoff.
- `uploader.py`: Outbound HTTPS delivery to `POST /api/v1/edge/events` (`X-Edge-Device-Token` + `Idempotency-Key`) and pre-signed S3/MinIO snapshot uploads.
- `nats_consumer.py`: Reads local NATS `events.detected` messages into SQLite.
- `heartbeat.py`: Collects CPU, RAM, disk, optional GPU, camera statuses, and software version every 30s.
- `licence_verifier.py`: Offline RSA-SHA256 verification of signed licence files (7-day grace period).
- `config_sync.py`: Outbound pull of camera & zone configurations.

See [signed_update_manager_spec.md](../documentation/edge/signed_update_manager_spec.md) for the signed update manager design.
