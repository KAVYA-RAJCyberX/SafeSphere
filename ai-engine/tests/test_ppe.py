import numpy as np
from ppe import PPEDetector, PPEMonitor, PPEStatus
from ppe.evaluate import compute_metrics
from tracking import Track


class AlwaysMissingHelmet(PPEDetector):
    def inspect_person(self, frame: np.ndarray, person_bbox: tuple[float, float, float, float]) -> PPEStatus:
        return PPEStatus(has_helmet=False, has_vest=True, confidence=0.91)


def test_ppe_monitor_requires_persistence_before_raising_violation() -> None:
    monitor = PPEMonitor(AlwaysMissingHelmet(), min_duration_seconds=3.0, min_frames=3, cooldown_seconds=60.0)
    frame = np.zeros((100, 100, 3), dtype=np.uint8)
    tr = Track(track_id=1, camera_id="cam1", label="person", confidence=0.9, bbox=(0.1, 0.1, 0.4, 0.9))

    assert monitor.evaluate(frame, [tr], timestamp=0.0) == []
    assert monitor.evaluate(frame, [tr], timestamp=1.5) == []
    events = monitor.evaluate(frame, [tr], timestamp=3.5)
    assert len(events) == 1
    assert events[0].missing_items == ["helmet"]
    # Suppressed during cooldown
    assert monitor.evaluate(frame, [tr], timestamp=10.0) == []


def test_ppe_eval_metrics() -> None:
    m = compute_metrics(tp=8, fp=2, fn=2, total_hours=2.0)
    assert m["precision"] == 0.8
    assert m["recall"] == 0.8
    assert m["false_positives_per_hour"] == 1.0
