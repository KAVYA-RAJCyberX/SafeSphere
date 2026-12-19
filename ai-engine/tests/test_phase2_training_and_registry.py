from pathlib import Path
from models.registry import ModelRegistry
from training.export_onnx import sha256_file
from training.small_flame_eval import classify_flame_observation, compute_bucket_metrics
from training.validate_dataset import detect_split_leakage, validate_manifest


def test_validate_manifest_example() -> None:
    res = validate_manifest(Path("datasets/manifest.example.json"))
    assert res["valid"] is True
    assert res["model"] == "fire"


def test_detect_split_leakage_catches_overlap() -> None:
    clean = detect_split_leakage(["a", "b"], ["c"], ["d"])
    assert clean["has_leakage"] is False

    leaked = detect_split_leakage(["a", "b"], ["b"], ["a"])
    assert leaked["has_leakage"] is True
    assert leaked["train_val_overlap"] == ["b"]
    assert leaked["train_test_overlap"] == ["a"]


def test_model_registry_states_checksum_and_rollback(tmp_path: Path) -> None:
    registry = ModelRegistry()
    statuses = {s.name: s for s in registry.status_all()}
    assert statuses["helmet"].load_status == "MODEL_NOT_CONFIGURED"
    assert statuses["fire"].load_status == "MODEL_NOT_CONFIGURED"

    fake_model = tmp_path / "fire.onnx"
    fake_model.write_bytes(b"placeholder-bytes-for-checksum-test")
    good_sha = sha256_file(fake_model)

    registry.select_version("fire", {"version": "1.0.0", "path": str(fake_model), "sha256": good_sha, "validation_status": "VALIDATED"})
    assert {s.name: s for s in registry.status_all()}["fire"].load_status == "READY"

    registry.select_version("fire", {"version": "1.1.0", "path": str(fake_model), "sha256": "deadbeef", "validation_status": "VALIDATED"})
    assert {s.name: s for s in registry.status_all()}["fire"].load_status == "MODEL_LOAD_FAILED"

    assert registry.rollback("fire") is True
    assert {s.name: s for s in registry.status_all()}["fire"].version == "1.0.0"


def test_small_flame_classification_and_bucket_metrics() -> None:
    assert classify_flame_observation(0.85, frames_seen=4) == "CONFIRMED_DETECTION"
    assert classify_flame_observation(0.55, frames_seen=1) == "CANDIDATE_REQUIRING_VERIFICATION"
    assert classify_flame_observation(0.25, frames_seen=1) == "UNCERTAIN_OBSERVATION"
    assert classify_flame_observation(0.05, frames_seen=1) == "NO_DETECTION"

    metrics = compute_bucket_metrics(
        [
            {"bucket": "small_flame", "is_flame": True, "classification": "CANDIDATE_REQUIRING_VERIFICATION"},
            {"bucket": "small_flame", "is_flame": True, "classification": "NO_DETECTION"},
            {"bucket": "large_flame", "is_flame": True, "classification": "CONFIRMED_DETECTION"},
            {"bucket": "large_flame", "is_flame": False, "classification": "NO_DETECTION"},
        ]
    )
    assert metrics["small_flame"]["recall"] == 0.5
    assert metrics["small_flame"]["false_negative_rate"] == 0.5
    assert metrics["large_flame"]["precision"] == 1.0
    assert metrics["large_flame"]["recall"] == 1.0
