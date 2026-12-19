from edge_agent.heartbeat import collect_heartbeat


def test_collect_heartbeat_includes_required_fields() -> None:
    hb = collect_heartbeat("0.1.0", [{"camera_id": "cam1", "status": "CONNECTED"}])
    assert hb["software_version"] == "0.1.0"
    assert "cpu_percent" in hb
    assert "ram_percent" in hb
    assert "disk_percent" in hb
    assert hb["cameras"] == [{"camera_id": "cam1", "status": "CONNECTED"}]
