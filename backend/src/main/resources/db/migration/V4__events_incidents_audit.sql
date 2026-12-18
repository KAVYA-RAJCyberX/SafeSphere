-- V4: Detection Events, Incidents, and Audit Logs

CREATE TABLE detection_events (
    id              UUID PRIMARY KEY,
    tenant_id       UUID             NOT NULL REFERENCES tenants(id),
    camera_id       UUID             NOT NULL REFERENCES cameras(id),
    type            VARCHAR(100)     NOT NULL,
    confidence      DOUBLE PRECISION NOT NULL CHECK (confidence >= 0.0 AND confidence <= 1.0),
    event_timestamp TIMESTAMPTZ      NOT NULL,
    bbox            JSONB            NOT NULL,
    evidence_path   VARCHAR(1024),
    created_at      TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_detection_events_tenant_ts ON detection_events (tenant_id, event_timestamp DESC);
CREATE INDEX idx_detection_events_camera_ts ON detection_events (camera_id, event_timestamp DESC);
CREATE INDEX idx_detection_events_type ON detection_events (type);

CREATE TABLE incidents (
    id          UUID PRIMARY KEY,
    tenant_id   UUID        NOT NULL REFERENCES tenants(id),
    event_id    UUID        NOT NULL REFERENCES detection_events(id),
    status      VARCHAR(50) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'RESOLVED', 'FALSE_POSITIVE')),
    assigned_to UUID        REFERENCES users(id),
    notes       TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_incidents_tenant_status ON incidents (tenant_id, status);
CREATE INDEX idx_incidents_event_id ON incidents (event_id);
CREATE INDEX idx_incidents_assigned_to ON incidents (assigned_to);

CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    user_id         UUID         REFERENCES users(id),
    action          VARCHAR(100) NOT NULL,
    entity          VARCHAR(100) NOT NULL,
    entity_id       UUID,
    ip              VARCHAR(45),
    event_timestamp TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_tenant_ts ON audit_logs (tenant_id, event_timestamp DESC);
CREATE INDEX idx_audit_logs_user_id ON audit_logs (user_id);
CREATE INDEX idx_audit_logs_entity ON audit_logs (entity, entity_id);
