from inference import Detection
from tracking import ByteTrackLite


def test_bytetrack_assigns_consistent_id_for_moving_box() -> None:
    tracker = ByteTrackLite(camera_id="cam1")
    t1 = tracker.update([Detection("person", 0.9, (0.10, 0.20, 0.25, 0.80))])
    t2 = tracker.update([Detection("person", 0.85, (0.13, 0.20, 0.28, 0.80))])
    # Low-confidence frame still keeps track via stage-2 association
    t3 = tracker.update([Detection("person", 0.25, (0.16, 0.20, 0.31, 0.80))])

    assert len(t1) == len(t2) == len(t3) == 1
    assert t1[0].track_id == t2[0].track_id == t3[0].track_id
