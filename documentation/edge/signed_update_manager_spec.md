# SafeSphere AI — Signed Update Manager Specification (Design Only)

## Goals
- Deliver software and model updates to on-site edge servers **over outbound HTTPS only**.
- Reject any package that is unsigned, corrupted, downgraded, or signed by an untrusted key.
- Guarantee atomic rollback if health checks fail after an update.

## Package Format
A release bundle consists of:
1. `manifest.json`: `version` (semver), `min_current_version`, `sha256` of archive, `released_at`, `expires_at`, `channel` (`stable` / `canary`).
2. `manifest.sig`: Detached **RSA-SHA256** (or Ed25519) signature over `manifest.json`.
3. `bundle.tar.gz`: Compressed container/binary/model payload.

## Verification Pipeline (Edge Agent)
1. **Check outbound** for newer manifest from release CDN.
2. **Verify signature** on `manifest.json` using the pinned **read-only public key** baked into the edge image.
3. **Anti-rollback check**: reject if `manifest.version <= current_version` or `now > manifest.expires_at`.
4. **Download & verify SHA-256** hash of `bundle.tar.gz` before unpacking.
5. **Staged apply**: unpack to `/opt/safesphere/releases/<version>/`, switch symlink atomically, restart service.
6. **Post-update health check**: verify local NATS, AI engine, and heartbeat succeed for 60 seconds; otherwise automatically switch symlink back to previous version and report failure in the next heartbeat.

## Security Controls
- Private signing keys live offline in CI/HSM — never on edge devices or in git.
- Key rotation supported via a signed `keys.json` carrying two overlapping public keys.
- All update attempts and rollbacks are logged locally and synced to the cloud audit log.
