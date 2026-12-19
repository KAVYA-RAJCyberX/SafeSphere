from rules_engine import ZonePolygon, ZoneRulesEngine, point_in_polygon
from tracking import Track


def test_polygon_geometric_edge_cases() -> None:
    square = [(0.2, 0.2), (0.8, 0.2), (0.8, 0.8), (0.2, 0.8)]
    assert point_in_polygon((0.5, 0.5), square) is True
    assert point_in_polygon((0.2, 0.5), square) is True  # edge
    assert point_in_polygon((0.2, 0.2), square) is True  # vertex
    assert point_in_polygon((0.1, 0.5), square) is False  # outside


def test_zone_intrusion_dwell_and_cooldown() -> None:
    zone = ZonePolygon(
        name="Restricted Bay",
        rule_type="RESTRICTED_AREA",
        points=[(0.4, 0.2), (0.9, 0.2), (0.9, 0.9), (0.4, 0.9)],
    )
    engine = ZoneRulesEngine([zone], min_dwell_seconds=2.0, cooldown_seconds=30.0)
    inside = Track(track_id=7, camera_id="cam1", label="person", confidence=0.9, bbox=(0.5, 0.3, 0.7, 0.8))

    assert engine.evaluate([inside], timestamp=0.0) == []
    assert engine.evaluate([inside], timestamp=1.0) == []
    events = engine.evaluate([inside], timestamp=2.5)
    assert len(events) == 1
    assert events[0].event_type == "ZONE_INTRUSION"
    # Cooldown suppresses duplicate
    assert engine.evaluate([inside], timestamp=10.0) == []
    # Emits again after cooldown
    assert len(engine.evaluate([inside], timestamp=33.0)) == 1
