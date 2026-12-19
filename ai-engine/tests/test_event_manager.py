from pathlib import Path
import numpy as np
from event_manager import EventManager


def test_event_manager_writes_snapshot_json_and_enforces_queue_limit(tmp_path: Path) -> None:
    em = EventManager(output_dir=tmp_path, max_queue_size=2)
    frame = np.zeros((240, 320, 3), dtype=np.uint8)

    e1 = em.record_event(frame, "cam1", "ZONE_INTRUSION", "Zone A", 0.9, (0.2, 0.2, 0.6, 0.8), track_id=1)
    assert Path(e1["snapshot_path"]).exists()
    assert Path(e1["event_json_path"]).exists()

    em.record_event(frame, "cam1", "PPE_VIOLATION", "Zone B", 0.8, (0.1, 0.1, 0.5, 0.7), track_id=2)
    em.record_event(frame, "cam1", "FIRE_SMOKE", "Zone C", 0.85, (0.3, 0.3, 0.7, 0.9))

    # Overflow policy DROP_OLDEST keeps queue bounded at 2
    assert em.queue_size() == 2
    pending = em.pending_events()
    types = [p["payload"]["type"] for p in pending]
    assert types == ["PPE_VIOLATION", "FIRE_SMOKE"]
