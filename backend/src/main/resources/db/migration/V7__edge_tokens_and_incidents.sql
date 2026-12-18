-- V7: Edge device auth token hash, event zone_name, incident workflow/escalation/feedback columns

ALTER TABLE edge_devices
    ADD COLUMN token_hash VARCHAR(64) UNIQUE;

ALTER TABLE detection_events
    ADD COLUMN zone_name VARCHAR(255) NOT NULL DEFAULT 'default';

CREATE INDEX idx_detection_events_dedup
    ON detection_events (tenant_id, camera_id, type, zone_name, event_timestamp DESC);

ALTER TABLE incidents
    ADD COLUMN acknowledged_at       TIMESTAMPTZ,
    ADD COLUMN resolved_at           TIMESTAMPTZ,
    ADD COLUMN escalated_at          TIMESTAMPTZ,
    ADD COLUMN false_positive_reason TEXT;

CREATE INDEX idx_incidents_escalation
    ON incidents (status, escalated_at, created_at);
