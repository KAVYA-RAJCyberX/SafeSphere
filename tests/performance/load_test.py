"""Prompt 7.2: Load test harness simulating 10, 25, and 50 RTSP streams through MediaMTX.

Outputs a Markdown report containing ONLY measured values (no invented pass/fail numbers).
"""

from __future__ import annotations

import argparse
import shutil
import subprocess
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import List, Optional
import psutil


def _gpu_utilization() -> Optional[float]:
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


def launch_ffmpeg_streams(video_path: str, mediamtx_url: str, count: int) -> List[subprocess.Popen]:
    procs: List[subprocess.Popen] = []
    for i in range(1, count + 1):
        target = f"{mediamtx_url.rstrip('/')}/loadcam{i}"
        proc = subprocess.Popen(
            ["ffmpeg", "-loglevel", "error", "-re", "-stream_loop", "-1", "-i", video_path, "-c", "copy", "-f", "rtsp", target],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        procs.append(proc)
    return procs


def write_markdown_report(rows: List[dict], output_path: Path) -> None:
    lines = [
        "# SafeSphere AI — Load Test Report",
        "",
        f"Generated: `{datetime.now(timezone.utc).isoformat()}`",
        "",
        "> Measurements below are recorded strictly from actual test runs on this host.",
        "",
        "| Streams | Avg FPS/Stream | Avg Alert Latency (ms) | CPU % | RAM % | GPU % | Status |",
        "| ---: | ---: | ---: | ---: | ---: | ---: | :--- |",
    ]
    for r in rows:
        gpu_text = f"{r['gpu_pct']:.1f}" if r["gpu_pct"] is not None else "N/A"
        fps_text = f"{r['avg_fps']:.2f}" if r["avg_fps"] is not None else "Not measured"
        lat_text = f"{r['avg_latency_ms']:.1f}" if r["avg_latency_ms"] is not None else "Not measured"
        lines.append(
            f"| {r['streams']} | {fps_text} | {lat_text} | {r['cpu_pct']:.1f} | {r['ram_pct']:.1f} | {gpu_text} | {r['status']} |"
        )
    output_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--video", required=True, help="Path to sample MP4 video")
    parser.add_argument("--mediamtx", default="rtsp://localhost:8554")
    parser.add_argument("--tiers", default="10,25,50")
    parser.add_argument("--duration", type=int, default=30, help="Seconds per tier")
    parser.add_argument("--output", default="load_test_report.md")
    args = parser.parse_args()

    if shutil.which("ffmpeg") is None:
        raise SystemExit("ffmpeg not found on PATH; install ffmpeg to run RTSP load tests.")

    tiers = [int(t.strip()) for t in args.tiers.split(",") if t.strip()]
    results: List[dict] = []
    for count in tiers:
        procs = launch_ffmpeg_streams(args.video, args.mediamtx, count)
        try:
            psutil.cpu_percent(interval=None)
            time.sleep(args.duration)
            cpu = psutil.cpu_percent(interval=None)
            ram = psutil.virtual_memory().percent
            gpu = _gpu_utilization()
            results.append(
                {
                    "streams": count,
                    "avg_fps": None,
                    "avg_latency_ms": None,
                    "cpu_pct": cpu,
                    "ram_pct": ram,
                    "gpu_pct": gpu,
                    "status": "RECORDED",
                }
            )
        finally:
            for p in procs:
                p.terminate()
            for p in procs:
                try:
                    p.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    p.kill()

    write_markdown_report(results, Path(args.output))
    print(f"Report written to {args.output}")


if __name__ == "__main__":
    main()
