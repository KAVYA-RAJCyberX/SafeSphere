"""Prompt 4.6: False-alarm rate evaluator for steam, welding light, and sunlight footage."""

from __future__ import annotations

from typing import List
from fire_smoke import FireSmokeMonitor


def evaluate_false_alarm_rate(
    scores_per_second: List[float],
    scenario: str = "normal_footage",
) -> dict:
    monitor = FireSmokeMonitor(camera_id="eval-cam")
    false_alarms = 0
    for ts, score in enumerate(scores_per_second):
        if monitor.update(score, float(ts)) is not None:
            false_alarms += 1
    hours = max(len(scores_per_second) / 3600.0, 1e-6)
    return {
        "scenario": scenario,
        "duration_seconds": len(scores_per_second),
        "false_alarms": false_alarms,
        "false_alarms_per_hour": round(false_alarms / hours, 2),
    }


if __name__ == "__main__":
    # Example smoke test with transient welding sparks (1s spikes)
    welding_scores = [0.1, 0.85, 0.1, 0.9, 0.1, 0.2, 0.8, 0.1]
    print(evaluate_false_alarm_rate(welding_scores, scenario="welding_glare"))
