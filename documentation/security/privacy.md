# SafeSphere AI — Privacy & Data Flow

SafeSphere AI is designed to help factories and warehouses deploy advisory safety analytics while keeping personal data exposure minimal. These controls **support compliance requirements** (such as India's DPDP Act and enterprise data-governance policies); they do not by themselves guarantee legal compliance.

## Data Flow
1. **On-site camera → AI Engine**: RTSP video stays on the customer's local network.
2. **Optional face blurring**: Before saving evidence snapshots, `ai-engine/event_manager/privacy.py` can blur the upper head region of detected person boxes.
3. **Edge Agent → Cloud (outbound HTTPS)**: Only structured event JSON and approved snapshot references are uploaded (no continuous video recording sent to the cloud by default).
4. **Cloud Storage & API**: Every record is scoped by `tenant_id`. Access to evidence snapshots is logged to `audit_logs` via `POST /api/v1/privacy/evidence-access`.

## Privacy Controls
- **Configurable retention per tenant**: `GET/PUT /api/v1/privacy/settings` sets `evidenceRetentionDays` (default 30 days) with an automatic scheduled deletion job.
- **Evidence access audit trail**: Logs who viewed/downloaded which evidence item, when, and from which IP.
- **Tenant data export**: `GET /api/v1/privacy/export` returns tenant-scoped metadata for data portability requests.
- **Tenant data deletion**: `DELETE /api/v1/privacy/data` removes tenant detection events and incidents in support of deletion requests.
- **No face recognition**: The tracker (`ByteTrackLite`) uses geometric bounding-box overlap only — no biometric or identity tracking.
