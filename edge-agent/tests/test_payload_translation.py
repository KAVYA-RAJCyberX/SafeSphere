from edge_agent.service import translate_event_payload


def test_translate_ai_engine_snake_case_to_backend_camel_case() -> None:
    raw = {
        "event_id": "abc-123",
        "camera_id": "cam-uuid-1",
        "type": "ZONE_INTRUSION",
        "zone_name": "Loading Bay",
        "confidence": 0.92,
        "timestamp": "2026-12-19T10:00:00+00:00",
        "bbox": {"x1": 0.2, "y1": 0.3, "x2": 0.5, "y2": 0.8},
        "snapshot_path": "output/abc-123.jpg",
    }
    out = translate_event_payload(raw)
    assert out["cameraId"] == "cam-uuid-1"
    assert out["zoneName"] == "Loading Bay"
    assert out["evidencePath"] == "output/abc-123.jpg"
    assert out["bbox"] == {"x": 0.2, "y": 0.3, "w": 0.3, "h": 0.5}
