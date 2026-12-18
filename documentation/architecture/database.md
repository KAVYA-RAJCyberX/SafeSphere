# SafeSphere AI — Database Architecture

SafeSphere AI uses **PostgreSQL 16** with **Flyway** migrations (`backend/src/main/resources/db/migration/`).

## Multi-Tenancy Model

- Every business table includes a non-null `tenant_id UUID` foreign key referencing `tenants(id)`.
- Tenant isolation is enforced in backend queries and indexes (e.g., `(tenant_id, event_timestamp DESC)` and `(tenant_id, status)`), never only in the UI.
- All primary keys are `UUID`, and every table tracks `created_at` and `updated_at` (`TIMESTAMPTZ`).

## Entity-Relationship Diagram

```mermaid
erDiagram
    TENANTS ||--o{ USERS : has
    ROLES ||--o{ USERS : assigns
    TENANTS ||--o{ SITES : owns
    TENANTS ||--o{ EDGE_DEVICES : owns
    SITES ||--o{ EDGE_DEVICES : hosts
    TENANTS ||--o{ CAMERAS : owns
    SITES ||--o{ CAMERAS : contains
    EDGE_DEVICES ||--o{ CAMERAS : processes
    TENANTS ||--o{ CAMERA_ZONES : owns
    CAMERAS ||--o{ CAMERA_ZONES : defines
    TENANTS ||--o{ LICENCES : holds
    SITES ||--o{ LICENCES : covers
    TENANTS ||--o{ DETECTION_EVENTS : owns
    CAMERAS ||--o{ DETECTION_EVENTS : emits
    TENANTS ||--o{ INCIDENTS : owns
    DETECTION_EVENTS ||--o{ INCIDENTS : triggers
    USERS ||--o{ INCIDENTS : assigned_to
    TENANTS ||--o{ AUDIT_LOGS : records
    USERS ||--o{ AUDIT_LOGS : performs

    TENANTS {
        uuid id PK
        string name
        string slug UK
        string status
        timestamptz created_at
        timestamptz updated_at
    }

    ROLES {
        string name PK
        string description
        timestamptz created_at
        timestamptz updated_at
    }

    USERS {
        uuid id PK
        uuid tenant_id FK
        string email
        string password_hash
        string role FK
        boolean mfa_enabled
        string status
        timestamptz created_at
        timestamptz updated_at
    }

    SITES {
        uuid id PK
        uuid tenant_id FK
        string name
        string location
        string timezone
        string status
        timestamptz created_at
        timestamptz updated_at
    }

    EDGE_DEVICES {
        uuid id PK
        uuid tenant_id FK
        uuid site_id FK
        string name
        timestamptz last_heartbeat
        string version
        string status
        timestamptz created_at
        timestamptz updated_at
    }

    CAMERAS {
        uuid id PK
        uuid tenant_id FK
        uuid site_id FK
        uuid edge_device_id FK
        string name
        string rtsp_url_encrypted
        string zone_name
        string status
        timestamptz created_at
        timestamptz updated_at
    }

    CAMERA_ZONES {
        uuid id PK
        uuid tenant_id FK
        uuid camera_id FK
        string name
        jsonb polygon_points
        string rule_type
        timestamptz created_at
        timestamptz updated_at
    }

    LICENCES {
        uuid id PK
        uuid tenant_id FK
        uuid site_id FK
        int max_cameras
        jsonb modules
        date start_date
        date expiry_date
        string status
        timestamptz created_at
        timestamptz updated_at
    }

    DETECTION_EVENTS {
        uuid id PK
        uuid tenant_id FK
        uuid camera_id FK
        string type
        double confidence
        timestamptz event_timestamp
        jsonb bbox
        string evidence_path
        timestamptz created_at
        timestamptz updated_at
    }

    INCIDENTS {
        uuid id PK
        uuid tenant_id FK
        uuid event_id FK
        string status
        uuid assigned_to FK
        string notes
        timestamptz created_at
        timestamptz updated_at
    }

    AUDIT_LOGS {
        uuid id PK
        uuid tenant_id FK
        uuid user_id FK
        string action
        string entity
        uuid entity_id
        string ip
        timestamptz event_timestamp
        timestamptz created_at
        timestamptz updated_at
    }
```

## Migrations Summary

- `V1__init.sql`: Initial Flyway baseline.
- `V2__tenants_and_iam.sql`: `tenants`, `roles` (seeded with `PLATFORM_ADMIN`, `TENANT_ADMIN`, `SITE_MANAGER`, `SAFETY_OFFICER`, `VIEWER`), and `users`.
- `V3__sites_devices_cameras_licences.sql`: `sites`, `edge_devices`, `cameras`, `camera_zones`, and `licences`.
- `V4__events_incidents_audit.sql`: `detection_events`, `incidents` (with `OPEN`, `ACKNOWLEDGED`, `RESOLVED`, `FALSE_POSITIVE` check constraint), and `audit_logs`.
