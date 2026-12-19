"""Prompt 4.2: Benchmark script reporting average latency (ms) and FPS per detector."""

from __future__ import annotations

import argparse
import time
from typing import List
import cv2
import numpy as np
from inference import Detector, OpenCVHogPersonDetector


def benchmark_detector(name: str, detector: Detector, frames: List[np.ndarray]) -> dict:
    start = time.perf_counter()
    for frame in frames:
        detector.detect(frame)
    elapsed = time.perf_counter() - start
    avg_ms = (elapsed / len(frames)) * 1000.0
    fps = len(frames) / elapsed if elapsed > 0 else 0.0
    result = {
        "model": name,
        "frames": len(frames),
        "avg_latency_ms": round(avg_ms, 2),
        "fps": round(fps, 2),
    }
    print(f"{name}: {result['frames']} frames | avg_latency={result['avg_latency_ms']} ms | fps={result['fps']}")
    return result


def load_frames(video_path: str | None, max_frames: int) -> List[np.ndarray]:
    if not video_path:
        return [np.zeros((480, 640, 3), dtype=np.uint8) for _ in range(max_frames)]
    cap = cv2.VideoCapture(video_path)
    frames: List[np.ndarray] = []
    while len(frames) < max_frames:
        ok, frame = cap.read()
        if not ok:
            break
        frames.append(frame)
    cap.release()
    return frames


def main() -> None:
    parser = argparse.ArgumentParser(description="Benchmark SafeSphere AI detector latency and FPS.")
    parser.add_argument("--video", default=None, help="Path to sample video file")
    parser.add_argument("--frames", type=int, default=15, help="Number of frames to benchmark")
    args = parser.parse_args()

    frames = load_frames(args.video, args.frames)
    if not frames:
        raise SystemExit("No frames loaded for benchmarking.")
    benchmark_detector("OpenCV-HOG-Person (Apache-2.0)", OpenCVHogPersonDetector(), frames)


if __name__ == "__main__":
    main()
