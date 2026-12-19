from safesphere_ai.models import BoundingBox, Detection
from safesphere_ai.tracker import IoUTracker, compute_iou


def test_compute_iou_overlap_and_disjoint() -> None:
    a = BoundingBox(x1=0.1, y1=0.1, x2=0.5, y2=0.5)
    b = BoundingBox(x1=0.1, y1=0.1, x2=0.5, y2=0.5)
    c = BoundingBox(x1=0.6, y1=0.6, x2=0.9, y2=0.9)
    assert compute_iou(a, b) == 1.0
    assert compute_iou(a, c) == 0.0


def test_tracker_keeps_stable_id_for_overlapping_detection() -> None:
    tracker = IoUTracker(iou_threshold=0.3)
    first = tracker.update(
        [Detection(label="person", confidence=0.9, bbox=BoundingBox(x1=0.2, y1=0.2, x2=0.4, y2=0.6))]
    )
    second = tracker.update(
        [Detection(label="person", confidence=0.88, bbox=BoundingBox(x1=0.22, y1=0.2, x2=0.42, y2=0.6))]
    )
    assert first[0].track_id == second[0].track_id
