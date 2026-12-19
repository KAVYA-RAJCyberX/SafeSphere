from pathlib import Path
import numpy as np
from safesphere_ai.config import EngineConfig
from safesphere_ai.detector import MockDetector
from safesphere_ai.models import BoundingBox, Detection, RuleType, ZoneConfig
from safesphere_ai.pipeline import AnalyticsPipeline


def test_pipeline_emits_deduplicated_event_and_saves_snapshot(tmp_path: Path) -> None:
    cfg = EngineConfig(
        camera_id="cam-1",
        rtsp_url="rtsp://localhost:8554/gate1",
        target_fps=2.0,
        confidence_threshold=0.5,
        snapshot_dir=str(tmp_path),
        dedup_window_seconds=60,
    )
    det = MockDetector(
        [Detection(label="person", confidence=0.9, bbox=BoundingBox(x1=0.2, y1=0.2, x2=0.4, y2=0.8))]
    )
    zones = [
        ZoneConfig(
            name="Gate 1",
            rule_type=RuleType.RESTRICTED_AREA,
            polygon=[(0.0, 0.0), (1.0, 0.0), (1.0, 1.0), (0.0, 1.0)],
        )
    ]
    pipeline = AnalyticsPipeline(config=cfg, detector=det, zones=zones)
    frame = np.zeros((480, 640, 3), dtype=np.uint8)

    first = pipeline.process_frame(frame, timestamp=100.0)
    assert len(first) == 1
    assert first[0].type == "RESTRICTED_AREA"
    assert first[0].evidence_path is not None
    assert Path(first[0].evidence_path).exists()

    # Throttled (0.1s later at 2 FPS)
    assert pipeline.process_frame(frame, timestamp=100.1) == []
    # Processed but deduplicated (5s later within 60s window)
    assert pipeline.process_frame(frame, timestamp=105.0) == []
    # Outside 60s dedup window -> emits again
    later = pipeline.process_frame(frame, timestamp=161.0)
    assert len(later) == 1
