-- V9: Subscription plans, tenant subscriptions, signed remote commands, and PLATFORM_SUPPORT role

INSERT INTO roles (name, description)
VALUES (
    'PLATFORM_SUPPORT',
    'Limited platform support role with metadata/health visibility and no automatic evidence access'
)
ON CONFLICT (name) DO NOTHING;

CREATE TABLE IF NOT EXISTS subscription_plans (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                VARCHAR(64) NOT NULL UNIQUE,
    name                VARCHAR(120) NOT NULL,
    billing_term        VARCHAR(32) NOT NULL CHECK (billing_term IN ('MONTHLY', 'QUARTERLY', 'ANNUAL', 'CUSTOM')),
    max_cameras         INTEGER NOT NULL CHECK (max_cameras > 0),
    max_sites           INTEGER NOT NULL CHECK (max_sites > 0),
    max_users           INTEGER NOT NULL CHECK (max_users > 0),
    enabled_modules     JSONB NOT NULL DEFAULT '[]'::jsonb,
    evidence_storage_gb INTEGER NOT NULL CHECK (evidence_storage_gb > 0),
    retention_days      INTEGER NOT NULL CHECK (retention_days > 0),
    support_level       VARCHAR(64) NOT NULL DEFAULT 'STANDARD',
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS tenant_subscriptions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    plan_id             UUID REFERENCES subscription_plans(id),
    installation_id     VARCHAR(120),
    state               VARCHAR(40) NOT NULL CHECK (state IN (
        'ACTIVE',
        'PAYMENT_PENDING',
        'GRACE_PERIOD',
        'SUSPENDED',
        'EXPIRED',
        'REACTIVATION_REQUIRED'
    )),
    max_cameras         INTEGER NOT NULL CHECK (max_cameras > 0),
    max_sites           INTEGER NOT NULL CHECK (max_sites > 0),
    max_users           INTEGER NOT NULL CHECK (max_users > 0),
    enabled_modules     JSONB NOT NULL DEFAULT '[]'::jsonb,
    start_date          DATE NOT NULL,
    expiry_date         DATE NOT NULL,
    grace_period_days   INTEGER NOT NULL DEFAULT 7 CHECK (grace_period_days >= 0),
    last_state_reason   TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_tenant_subscriptions_tenant_id ON tenant_subscriptions(tenant_id);
CREATE INDEX IF NOT EXISTS idx_tenant_subscriptions_state ON tenant_subscriptions(state);
CREATE INDEX IF NOT EXISTS idx_tenant_subscriptions_installation_id ON tenant_subscriptions(installation_id);

CREATE TABLE IF NOT EXISTS remote_commands (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    subscription_id     UUID NOT NULL REFERENCES tenant_subscriptions(id),
    installation_id     VARCHAR(120) NOT NULL,
    command_type        VARCHAR(64) NOT NULL CHECK (command_type IN (
        'ACTIVATE',
        'SUSPEND',
        'REACTIVATE',
        'RENEW',
        'UPDATE_LIMITS',
        'UPDATE_MODULES'
    )),
    payload             JSONB NOT NULL,
    payload_base64      TEXT NOT NULL,
    signature_base64    TEXT NOT NULL,
    algorithm           VARCHAR(32) NOT NULL DEFAULT 'SHA256withRSA',
    nonce               VARCHAR(128) NOT NULL UNIQUE,
    issued_by           UUID REFERENCES users(id),
    issued_at           TIMESTAMPTZ NOT NULL,
    expires_at          TIMESTAMPTZ NOT NULL,
    status              VARCHAR(32) NOT NULL CHECK (status IN ('ISSUED', 'APPLIED', 'REJECTED', 'EXPIRED')),
    previous_state      VARCHAR(40),
    new_state           VARCHAR(40),
    applied_at          TIMESTAMPTZ,
    result_message      TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_remote_commands_tenant_id ON remote_commands(tenant_id);
CREATE INDEX IF NOT EXISTS idx_remote_commands_subscription_id ON remote_commands(subscription_id);
CREATE INDEX IF NOT EXISTS idx_remote_commands_installation_id ON remote_commands(installation_id);

-- Seed configurable baseline plans (idempotent)
INSERT INTO subscription_plans (code, name, billing_term, max_cameras, max_sites, max_users, enabled_modules, evidence_storage_gb, retention_days, support_level, active)
VALUES
    ('STARTER', 'Starter Factory Plan', 'MONTHLY', 10, 1, 5, '["PPE","ZONE"]'::jsonb, 50, 30, 'STANDARD', TRUE),
    ('INDUSTRIAL', 'Industrial Plant Plan', 'ANNUAL', 50, 5, 25, '["PPE","ZONE","FIRE_SMOKE","VEHICLE"]'::jsonb, 500, 90, 'PRIORITY', TRUE),
    ('ENTERPRISE', 'Enterprise Multi-Site Plan', 'CUSTOM', 250, 25, 100, '["PPE","ZONE","FIRE_SMOKE","VEHICLE"]'::jsonb, 2000, 180, 'DEDICATED', TRUE)
ON CONFLICT (code) DO NOTHING;
