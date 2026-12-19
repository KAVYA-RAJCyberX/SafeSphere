# SafeSphere AI — Security Review

Scope: Full repository review (`backend/`, `frontend/`, `ai-engine/`, `edge-agent/`, `infrastructure/`).

## Findings Ranked by Severity

| ID | Severity | Area | Finding | Status |
| :--- | :--- | :--- | :--- | :--- |
| SEC-01 | **HIGH** | Unencrypted sensitive fields | `CameraController.createCamera` persisted `request.rtspUrlEncrypted()` directly instead of encrypting it with `RtspEncryptionService` (AES-256-GCM). | **FIXED** — wired `RtspEncryptionService.encrypt(...)` in `CameraController`. |
| SEC-02 | **HIGH** | Containers | `ai-engine/Dockerfile` and `edge-agent/Dockerfile` ran as `root`. | **FIXED** — added non-root `safesphere` user to both Dockerfiles (`backend/` and `frontend/` were already non-root). |
| SEC-03 | **HIGH** | Security Headers (OWASP A05) | `SecurityConfig.java` lacked explicit CSP, `X-Content-Type-Options`, `X-Frame-Options: DENY`, and `Referrer-Policy`. | **FIXED** — added explicit security headers in `SecurityConfig.java`. |
| SEC-04 | **MEDIUM** | Dependencies (OWASP A06) | `npm install` warned that `next@14.2.21` has a published security advisory. | **OPEN** — upgrade `next` to the latest patched 14.2.x/15.x release and re-run `npm audit`. |
| SEC-05 | **MEDIUM** | Rate Limiting | `LoginRateLimiter` is in-memory only; `/api/v1/auth/refresh` and password reset should share Redis-backed rate limiting in multi-instance production. | **OPEN** — migrate to Redis before horizontal scaling. |
| SEC-06 | **MEDIUM** | Key Management | `LicenceSigner` generates an ephemeral RSA key pair when `LICENCE_RSA_PRIVATE_KEY` is unset (acceptable for dev/test only). | **OPEN** — enforce non-empty key check when `prod` profile is active. |
| SEC-07 | **LOW** | CORS | Default dev allow-list is `http://localhost:3000`. Production must set `CORS_ALLOWED_ORIGINS` strictly to customer HTTPS origins. | **Documented** in `tls_and_secrets.md`. |

## Verified Controls (Pass)
- **Tenant isolation**: `TenantContext` + `TenantFilterAspect` + explicit `findByIdAndTenantId` on repositories; verified by cross-tenant `404` tests for cameras, camera zones, analytics, and reports.
- **JWT handling**: HS256 access tokens (15 min), random refresh tokens stored SHA-256 hashed in DB, rotated on refresh and revoked on logout.
- **SQL injection**: All JPA and `JdbcTemplate` queries use parameterized bindings (`?` / `:param`).
- **Secrets in code**: Zero hardcoded production passwords, keys, or URLs; `.env` is gitignored across all modules.
- **Edge exposure**: `edge-agent/` opens zero inbound ports (outbound HTTPS only).
