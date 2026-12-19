"""Collects edge host telemetry (CPU, RAM, disk, optional GPU, cameras, version) every 30s."""

from __future__ import annotations

import shutil
import subprocess
from datetime import datetime, timezone
from typing import Dict, List, Optional
import psutil


def _read_gpu_utilization() -> Optional[float]:
    if shutil.which("nvidia-smi") is None:
        return None
    try:
        out = subprocess.check_output(
            ["nvidia-smi", "--query-gpu=utilization.gpu", "--format=csv,noheader,nounits"],
            text=True,
            timeout=2,
        ).strip()
        return float(out.splitlines()[0].strip()) if out else None
    except Exception:
        return None


def collect_heartbeat(software_version: str, camera_statuses: List[Dict]) -> dict:
    mem = psutil.virtual_memory()
    disk = psutil.disk_usage("/")
    return {
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "software_version": software_version,
        "cpu_percent": psutil.cpu_percent(interval=None),
        "ram_percent": mem.percent,
        "ram_used_mb": round(mem.used / (1024 * 1024), 1),
        "disk_percent": disk.percent,
        "disk_free_gb": round(disk.free / (1024 * 1024 * 1024), 2),
        "gpu_percent": _read_gpu_utilization(),
        "cameras": camera_statuses,
    }
