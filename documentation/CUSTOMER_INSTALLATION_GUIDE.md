# SafeSphere AI — Customer Installation Guide

## Supported Deployment Modes

### Mode A — Customer On-Premises Installation
All services (`postgres`, `redis`, `nats`, `minio`, `mediamtx`, `backend`, `frontend`, `ai-engine`, `edge-agent`) run on the customer's own factory server. Continuous camera streams never leave the customer LAN.

### Mode B — Hybrid Installation
Video processing runs locally on the customer edge server. Only explicitly authorised data (heartbeat, health, licence status, camera status, incident metadata, and selected evidence) is synchronised outbound over HTTPS to the central cloud platform.

---

## 1. Run Preflight Checks
```powershell
.\ai-engine\.venv\Scripts\python.exe installer\common\preflight.py
```

## 2. Windows Installation & Management (PowerShell)
```powershell
.\installer\windows\safesphere.ps1 -Action install
.\installer\windows\safesphere.ps1 -Action health
.\installer\windows\safesphere.ps1 -Action logs
.\installer\windows\safesphere.ps1 -Action backup
.\installer\windows\safesphere.ps1 -Action update
.\installer\windows\safesphere.ps1 -Action stop
.\installer\windows\safesphere.ps1 -Action uninstall   # preserves persistent data
```

## 3. Linux Installation & Management (Bash)
```bash
chmod +x installer/linux/safesphere.sh
./installer/linux/safesphere.sh install
./installer/linux/safesphere.sh health
./installer/linux/safesphere.sh backup
./installer/linux/safesphere.sh update
./installer/linux/safesphere.sh uninstall              # preserves persistent data
```

## 4. Setup Wizard
Open `http://localhost:3000/setup` after logging in to complete the 11-step onboarding checklist.

> **Data safety:** Upgrades and standard uninstalls preserve all customer database and evidence volumes. Pass `-PurgeData` (Windows) or `PURGE_DATA=true` (Linux) only when intentionally wiping an installation.
