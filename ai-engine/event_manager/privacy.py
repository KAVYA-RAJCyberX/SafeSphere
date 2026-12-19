"""Optional face blurring helper for stored evidence snapshots."""

from __future__ import annotations

from typing import Iterable, Tuple
import cv2
import numpy as np


def blur_person_heads(
    frame: np.ndarray,
    person_boxes: Iterable[Tuple[float, float, float, float]],
    head_ratio: float = 0.25,
) -> np.ndarray:
    """Applies Gaussian blur to the upper portion of each normalized person box."""
    output = frame.copy()
    height, width = output.shape[:2]

    for x1, y1, x2, y2 in person_boxes:
        px1 = max(0, int(x1 * width))
        py1 = max(0, int(y1 * height))
        px2 = min(width, int(x2 * width))
        head_bottom = min(height, int((y1 + (y2 - y1) * head_ratio) * height))

        if px2 <= px1 or head_bottom <= py1:
            continue

        roi = output[py1:head_bottom, px1:px2]
        output[py1:head_bottom, px1:px2] = cv2.GaussianBlur(roi, (31, 31), 0)

    return output
