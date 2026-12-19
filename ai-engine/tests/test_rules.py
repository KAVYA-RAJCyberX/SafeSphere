from safesphere_ai.models import BoundingBox, RuleType, TrackedObject, ZoneConfig
from safesphere_ai.rules import RuleEngine


def test_restricted_area_and_ppe_rules() -> None:
    zones = [
        ZoneConfig(
            name="Restricted Zone A",
            rule_type=RuleType.RESTRICTED_AREA,
            polygon=[(0.0, 0.0), (0.5, 0.0), (0.5, 1.0), (0.0, 1.0)],
        ),
        ZoneConfig(
            name="Assembly PPE Zone",
            rule_type=RuleType.PPE_REQUIRED,
            polygon=[(0.5, 0.0), (1.0, 0.0), (1.0, 1.0), (0.5, 1.0)],
        ),
    ]
    engine = RuleEngine(camera_id="cam-1", confidence_threshold=0.5)

    tracks = [
        TrackedObject(
            track_id=1,
            label="person",
            confidence=0.92,
            bbox=BoundingBox(x1=0.1, y1=0.2, x2=0.3, y2=0.8),
        ),
        TrackedObject(
            track_id=2,
            label="no_helmet",
            confidence=0.85,
            bbox=BoundingBox(x1=0.6, y1=0.2, x2=0.8, y2=0.7),
        ),
        TrackedObject(
            track_id=3,
            label="person",
            confidence=0.2,  # below threshold
            bbox=BoundingBox(x1=0.1, y1=0.2, x2=0.3, y2=0.8),
        ),
    ]

    events = engine.evaluate(tracks, zones)
    assert len(events) == 2
    assert {(e.type, e.zone_name) for e in events} == {
        ("RESTRICTED_AREA", "Restricted Zone A"),
        ("PPE", "Assembly PPE Zone"),
    }
