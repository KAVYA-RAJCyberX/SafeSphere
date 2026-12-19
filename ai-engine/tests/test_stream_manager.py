from pathlib import Path
from stream_manager import StreamManager


def test_stream_manager_loads_yaml_and_tracks_status(tmp_path: Path) -> None:
    cfg = tmp_path / "cameras.yaml"
    cfg.write_text(
        """
cameras:
  - camera_id: cam1
    rtsp_url: rtsp://localhost:8554/cam1
    target_fps: 2.0
    max_reconnect_seconds: 60.0
    enabled: true
  - camera_id: cam_disabled
    rtsp_url: rtsp://localhost:8554/cam2
    enabled: false
""",
        encoding="utf-8",
    )
    mgr = StreamManager(cfg)
    assert list(mgr.connectors.keys()) == ["cam1"]
    statuses = mgr.statuses()
    assert statuses[0]["camera_id"] == "cam1"
    assert statuses[0]["status"] == "OFFLINE"
