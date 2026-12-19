-- V8: Idempotency key support for edge event ingestion

ALTER TABLE detection_events
    ADD COLUMN idempotency_key VARCHAR(128);

CREATE UNIQUE INDEX uq_detection_events_tenant_idem
    ON detection_events (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
