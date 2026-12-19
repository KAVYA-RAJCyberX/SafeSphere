# SafeSphere AI — TLS & Secrets Management Guide

## TLS Configuration
- Terminate **TLS 1.3 / 1.2** at the reverse proxy or ingress (e.g., Nginx, Caddy, or cloud ALB/Cloudflare) in front of `backend` (`:8080`) and `frontend` (`:3000`).
- Disable TLS 1.0/1.1 and weak ciphers.
- Redirect all HTTP (`:80`) traffic to HTTPS (`:443`) and enable HSTS (`Strict-Transport-Security: max-age=31536000; includeSubDomains`).
- Set `CORS_ALLOWED_ORIGINS` in production strictly to your HTTPS dashboard origin(s) — never `*`.
- Edge agents connect **outbound only** over HTTPS (`POST /api/v1/edge/events`). Verify server certificates (never disable TLS verification).

## Secrets Management
1. **Local dev**: Store values in gitignored `.env` files (copied from `.env.example`).
2. **Production**: Inject secrets from a dedicated secrets manager (AWS Secrets Manager, GCP Secret Manager, Azure Key Vault, or HashiCorp Vault). Never bake secrets into Docker images or git commits.
3. **Key rotation schedule**:
   - `JWT_SECRET` (min 32 bytes): rotate every 90 days.
   - `RTSP_ENCRYPTION_KEY`: rotate using versioned envelopes (`v1:` prefix in `RtspEncryptionService`).
   - `LICENCE_RSA_PRIVATE_KEY`: keep offline in HSM/CI secrets; pin public key on edge agents.
   - Edge device tokens: revocable per device in `edge_devices`.
