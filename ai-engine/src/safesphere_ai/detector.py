"""Detector interface and non-AGPL stub for local testing and ONNX integration."""

from __future__ import annotations

from abc import ABC, abstractmethod
from typing import List
import numpy as np
from safesphere_ai.models import Detection


class BaseDetector(ABC):
    @abstractmethod
    def detect(self, frame: np.ndarray) -> List[Detection]:
        """Run object detection on a BGR frame and return normalized detections."""


class MockDetector(BaseDetector):
    """Deterministic detector used for tests and local laptop smoke runs."""

    def __init__(self, detections: List[Detection] | None = None) -> None:
        self._detections = detections or []

    def detect(self, frame: np.ndarray) -> List[Detection]:
        return list(self._detections)
