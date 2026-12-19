"""Auto-discover local USB / built-in cameras and build source options for ai-engine."""

from __future__ import annotations

import argparse
import json
from typing import List
import cv2


def discover_usb_cameras(max_index: int = 5) -> List[dict]:
    """Probes local camera indices 0..max_index using OpenCV."""
    found: List[dict] = []
    for idx in range(max_index + 1):
        cap = cv2.VideoCapture(idx)
        try:
            if cap.isOpened():
                ok, frame = cap.read()
                if ok and frame is not None:
                    h, w = frame.shape[:2]
                    found.append(
                        {
                            "index": idx,
                            "uri": f"usb://{idx}",
                            "name": f"USB Camera {idx}",
                            "width": int(w),
                            "height": int(h),
                            "type": "USB",
                        }
                    )
        finally:
            cap.release()
    return found


def main() -> None:
    parser = argparse.ArgumentParser(description="Detect attached USB cameras.")
    parser.add_argument("--max-index", type=int, default=5)
    args = parser.parse_args()
    print(json.dumps(discover_usb_cameras(args.max_index), indent=2))


if __name__ == "__main__":
    main()
