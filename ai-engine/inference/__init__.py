"""Prompt 4.2: Model-agnostic inference layer (permissively licensed)."""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import List, Optional, Tuple
import cv2
import numpy as np


@dataclass(frozen=True)
class Detection:
    label: str
    confidence: float
    bbox: Tuple[float, float, float, float]  # normalized (x1, y1, x2, y2)

    def foot_point(self) -> Tuple[float, float]:
        x1, _, x2, y2 = self.bbox
        return ((x1 + x2) / 2.0, y2)


@dataclass(frozen=True)
class InferenceConfig:
    model_path: Optional[str] = None
    confidence_threshold: float = 0.5
    device: str = "cpu"  # "cpu" | "cuda"


class Detector(ABC):
    @abstractmethod
    def detect(self, frame: np.ndarray) -> List[Detection]:
        """Detect objects in a single BGR frame."""

    def detect_batch(self, frames: List[np.ndarray]) -> List[List[Detection]]:
        """Batch detection across multiple camera frames."""
        return [self.detect(f) for f in frames]


class OnnxPersonDetector(Detector):
    """ONNX Runtime person detector (e.g. Apache-2.0 YOLOX-s / SSD-MobileNetV2 exported to ONNX)."""

    def __init__(self, config: InferenceConfig) -> None:
        if not config.model_path:
            raise ValueError("model_path is required for OnnxPersonDetector")
        import onnxruntime as ort

        self.config = config
        providers = (
            ["CUDAExecutionProvider", "CPUExecutionProvider"]
            if config.device.lower() == "cuda"
            else ["CPUExecutionProvider"]
        )
        self.session = ort.InferenceSession(config.model_path, providers=providers)
        self.input_name = self.session.get_inputs()[0].name
        self.input_shape = self.session.get_inputs()[0].shape

    def _preprocess(self, frame: np.ndarray) -> np.ndarray:
        h = self.input_shape[2] if isinstance(self.input_shape[2], int) else 640
        w = self.input_shape[3] if isinstance(self.input_shape[3], int) else 640
        resized = cv2.resize(frame, (w, h))
        rgb = cv2.cvtColor(resized, cv2.COLOR_BGR2RGB).astype(np.float32) / 255.0
        chw = np.transpose(rgb, (2, 0, 1))
        return np.expand_dims(chw, axis=0)

    def detect(self, frame: np.ndarray) -> List[Detection]:
        blob = self._preprocess(frame)
        outputs = self.session.run(None, {self.input_name: blob})
        detections: List[Detection] = []
        # Expected generic post-processed ONNX output: [N, 6] -> x1, y1, x2, y2, score, class_id (normalized or pixel)
        arr = np.squeeze(outputs[0])
        if arr.ndim == 2 and arr.shape[1] >= 6:
            h, w = frame.shape[:2]
            for row in arr:
                score = float(row[4])
                cls_id = int(row[5])
                if cls_id != 0 or score < self.config.confidence_threshold:
                    continue
                x1, y1, x2, y2 = float(row[0]), float(row[1]), float(row[2]), float(row[3])
                if max(x1, y1, x2, y2) > 1.5:
                    x1, x2 = x1 / w, x2 / w
                    y1, y2 = y1 / h, y2 / h
                detections.append(
                    Detection(
                        label="person",
                        confidence=min(1.0, max(0.0, score)),
                        bbox=(max(0.0, x1), max(0.0, y1), min(1.0, x2), min(1.0, y2)),
                    )
                )
        return detections


class OpenCVHogPersonDetector(Detector):
    """Built-in Apache-2.0 OpenCV HOG person detector (no external weights download needed)."""

    def __init__(self, confidence_threshold: float = 0.3) -> None:
        self.confidence_threshold = confidence_threshold
        self.hog = cv2.HOGDescriptor()
        self.hog.setSVMDetector(cv2.HOGDescriptor_getDefaultPeopleDetector())

    def detect(self, frame: np.ndarray) -> List[Detection]:
        h, w = frame.shape[:2]
        rects, weights = self.hog.detectMultiScale(frame, winStride=(8, 8), padding=(4, 4), scale=1.05)
        results: List[Detection] = []
        for (x, y, rw, rh), weight in zip(rects, weights):
            conf = float(min(1.0, max(0.0, weight)))
            if conf < self.confidence_threshold:
                continue
            results.append(
                Detection(
                    label="person",
                    confidence=conf,
                    bbox=(x / w, y / h, (x + rw) / w, (y + rh) / h),
                )
            )
        return results
