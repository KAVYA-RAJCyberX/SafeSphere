"""Cross-platform preflight checker for SafeSphere AI customer installations."""

from __future__ import annotations

import json
import os
import platform
import shutil
import socket
import psutil

REQUIRED_PORTS = [3000, 8081, 5432, 6379, 4222, 9000, 8554]


def _port_in_use(port: int) -> bool:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(0.5)
        return s.connect_ex(("127.0.0.1", port)) == 0


def run_preflight() -> dict:
    mem = psutil.virtual_memory()
    disk = psutil.disk_usage(os.path.abspath(os.sep))
    docker_ok = shutil.which("docker") is not None
    ram_gb = round(mem.total / (1024 ** 3), 2)
    disk_free_gb = round(disk.free / (1024 ** 3), 2)
    cpu_cores = os.cpu_count() or 1
    busy_ports = [p for p in REQUIRED_PORTS if _port_in_use(p)]

    checks = {
        "os": f"{platform.system()} {platform.release()}",
        "cpu_cores": cpu_cores,
        "ram_gb": ram_gb,
        "disk_free_gb": disk_free_gb,
        "docker_installed": docker_ok,
        "busy_ports": busy_ports,
        "ready": docker_ok and ram_gb >= 8.0 and disk_free_gb >= 20.0,
    }
    return checks


if __name__ == "__main__":
    print(json.dumps(run_preflight(), indent=2))
