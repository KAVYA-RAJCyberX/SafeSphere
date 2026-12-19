# SafeSphere AI — Subscription and Remote Management

> **Advisory notice:** SafeSphere AI is an advisory video analytics layer. Subscription suspension or expiry **never** disables certified fire alarms, emergency systems, or unrelated customer safety infrastructure, and **never** deletes customer incidents or evidence data.

## 1. Roles and Access Boundaries

All permissions are enforced on the backend with `@PreAuthorize` and Hibernate tenant filtering (`TenantFilterAspect`). Hiding frontend buttons is never relied upon for security.

| Role | Mapping | Permissions |
| --- | --- | --- |
| `PLATFORM_ADMIN` | Platform Owner | Full subscription plan management, create/renew/suspend/reactivate customer subscriptions, issue signed remote commands, view platform overview, audit logs. |
| `PLATFORM_SUPPORT` | Platform Support | Read-only access to platform overview metadata and command history. No automatic camera credential or evidence access. |
| `TENANT_ADMIN` | Customer Administrator | Manage own organisation's sites, cameras, users, view own subscription, and apply signed commands addressed to own tenant. |
| `SITE_MANAGER` / `SAFETY_OFFICER` / `VIEWER` | Customer Operator | Operate within assigned tenant/site permissions only. Cannot access platform administration or remote command endpoints. |

## 2. Configurable Subscription Plans

Database table: `subscription_plans` (seeded idempotently in `V9__subscriptions_and_remote_commands.sql`).

Dimensions:
- `code`, `name`, `billing_term` (`MONTHLY`, `QUARTERLY`, `ANNUAL`, `CUSTOM`)
- `max_cameras`, `max_sites`, `max_users`
- `enabled_modules` (JSON array: `PPE`, `ZONE`, `FIRE_SMOKE`, `VEHICLE`)
- `evidence_storage_gb`, `retention_days`, `support_level`, `active`

## 3. Subscription States

Database table: `tenant_subscriptions` (tenant-scoped via `tenant_id`).

Supported states:
- `ACTIVE`
- `PAYMENT_PENDING`
- `GRACE_PERIOD`
- `SUSPENDED`
- `EXPIRED`
- `REACTIVATION_REQUIRED`

**Data preservation:** Transitioning to `SUSPENDED` or `EXPIRED` preserves all incidents, snapshots, sites, cameras, and audit logs. Customer administrators can export their data according to contractual policy.

## 4. Signed Remote Command System

There is **no unrestricted remote shell**. Only explicit product-management command types are accepted:

- `ACTIVATE`
- `SUSPEND`
- `REACTIVATE`
- `RENEW`
- `UPDATE_LIMITS`
- `UPDATE_MODULES`

Every command record in `remote_commands` contains:
- `id` (command UUID), `tenant_id`, `subscription_id`, `installation_id`
- `command_type`, `payload` (JSONB), `payload_base64`
- `signature_base64` (`SHA256withRSA` signed via `LicenceSigner`)
- `nonce` (unique UUID — prevents replay attacks)
- `issued_by`, `issued_at`, `expires_at`
- `status` (`ISSUED`, `APPLIED`, `REJECTED`, `EXPIRED`)
- `previous_state`, `new_state`, `applied_at`, `result_message`

### Verification & Replay Protection
`POST /api/v1/subscriptions/commands/{commandId}/verify-apply`:
1. Rejects any command not in `ISSUED` status (`409 Conflict` — replay rejected).
2. Rejects any command past `expires_at` (`409 Conflict`).
3. Verifies the `SHA256withRSA` signature over `payload_base64` and ensures it matches the stored payload (`403 Forbidden` on tamper, marked `REJECTED` and audited).
4. Updates subscription state atomically, records `previous_state` and `new_state`, and writes an audit log entry.

### Offline Grace Period Policy
If the central subscription service is temporarily unreachable, an edge installation continues operating within its configured `grace_period_days` (default `7` days) using its last verified signed licence file rather than abruptly halting monitoring.

## 5. API Endpoints

| Method | Path | Roles | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/subscriptions/plans` | Authenticated | List active subscription plans |
| `POST` | `/api/v1/subscriptions/plans` | `PLATFORM_ADMIN` | Create a new configurable plan |
| `GET` | `/api/v1/subscriptions` | `PLATFORM_ADMIN`, `PLATFORM_SUPPORT`, `TENANT_ADMIN` | List subscriptions (tenant-scoped for `TENANT_ADMIN`) |
| `POST` | `/api/v1/subscriptions` | `PLATFORM_ADMIN` | Create a customer subscription |
| `GET` | `/api/v1/subscriptions/overview` | `PLATFORM_ADMIN`, `PLATFORM_SUPPORT` | Platform overview (no camera passwords or licence secrets) |
| `POST` | `/api/v1/subscriptions/{id}/commands` | `PLATFORM_ADMIN` | Issue a signed remote command |
| `GET` | `/api/v1/subscriptions/{id}/commands` | `PLATFORM_ADMIN`, `PLATFORM_SUPPORT`, `TENANT_ADMIN` | List command history |
| `POST` | `/api/v1/subscriptions/commands/{commandId}/verify-apply` | `PLATFORM_ADMIN`, `TENANT_ADMIN` | Verify signature, expiry, replay nonce, and apply command |

## 6. Platform Owner Dashboard
Available at `/platform-admin` in the frontend (visible to `PLATFORM_ADMIN` and `PLATFORM_SUPPORT`). Includes customer search, state filtering, camera usage (`registered / max`), enabled modules, expiry dates, configured plans, and signed Suspend/Reactivate actions for `PLATFORM_ADMIN`.
