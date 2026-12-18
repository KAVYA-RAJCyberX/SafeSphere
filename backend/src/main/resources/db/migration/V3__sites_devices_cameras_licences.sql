-- V3: Sites, Edge Devices, Cameras, Camera Zones, and Licences

CREATE TABLE sites (
    id          UUID PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenants(id),
    name        VARCHAR(255) NOT NULL,
    location    VARCHAR(500),
    timezone    VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    status      VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_sites_tenant_id ON sites (tenant_id);

CREATE TABLE edge_devices (
    id             UUID PRIMARY KEY,
    tenant_id      UUID         NOT NULL REFERENCES tenants(id),
    site_id        UUID         NOT NULL REFERENCES sites(id),
    name           VARCHAR(255) NOT NULL,
    last_heartbeat TIMESTAMPTZ,
    version        VARCHAR(64),
    status         VARCHAR(50)  NOT NULL DEFAULT 'OFFLINE',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_edge_devices_tenant_id ON edge_devices (tenant_id);
CREATE INDEX idx_edge_devices_site_id ON edge_devices (site_id);

CREATE TABLE cameras (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    site_id            UUID         NOT NULL REFERENCES sites(id),
    edge_device_id     UUID         REFERENCES edge_devices(id),
    name               VARCHAR(255) NOT NULL,
    rtsp_url_encrypted TEXT         NOT NULL,
    zone_name          VARCHAR(255),
    status             VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_cameras_tenant_id ON cameras (tenant_id);
CREATE INDEX idx_cameras_site_id ON cameras (site_id);
CREATE INDEX idx_cameras_edge_device_id ON cameras (edge_device_id);

CREATE TABLE camera_zones (
    id             UUID PRIMARY KEY,
    tenant_id      UUID         NOT NULL REFERENCES tenants(id),
    camera_id      UUID         NOT NULL REFERENCES cameras(id) ON DELETE CASCADE,
    name           VARCHAR(255) NOT NULL,
    polygon_points JSONB        NOT NULL,
    rule_type      VARCHAR(100) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_camera_zones_tenant_id ON camera_zones (tenant_id);
CREATE INDEX idx_camera_zones_camera_id ON camera_zones (camera_id);

CREATE TABLE licences (
    id          UUID PRIMARY KEY,
    tenant_id   UUID        NOT NULL REFERENCES tenants(id),
    site_id     UUID        NOT NULL REFERENCES sites(id),
    max_cameras INTEGER     NOT NULL CHECK (max_cameras > 0),
    modules     JSONB       NOT NULL DEFAULT '[]'::jsonb,
    start_date  DATE        NOT NULL,
    expiry_date DATE        NOT NULL,
    status      VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_licences_dates CHECK (expiry_date >= start_date)
);

CREATE INDEX idx_licences_tenant_id ON licences (tenant_id);
CREATE INDEX idx_licences_site_id ON licences (site_id);
CREATE INDEX idx_licences_status_expiry ON licences (status, expiry_date);
