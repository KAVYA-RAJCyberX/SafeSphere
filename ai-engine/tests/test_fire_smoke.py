from fire_smoke import ADVISORY_NOTE, FireSmokeMonitor
from fire_smoke.evaluate_false_alarms import evaluate_false_alarm_rate


def test_fire_smoke_requires_persistence_and_marks_advisory() -> None:
    monitor = FireSmokeMonitor(camera_id="cam1", min_confidence=0.65, min_frames=3, min_duration_seconds=3.0)
    assert monitor.update(0.85, timestamp=0.0) is None
    assert monitor.update(0.88, timestamp=1.5) is None
    ev = monitor.update(0.90, timestamp=3.5)
    assert ev is not None
    assert ev.advisory is True
    assert ev.disclaimer == ADVISORY_NOTE


def test_welding_glare_spikes_produce_zero_false_alarms() -> None:
    result = evaluate_false_alarm_rate([0.1, 0.9, 0.1, 0.85, 0.1, 0.95, 0.1], scenario="welding_glare")
    assert result["false_alarms"] == 0
