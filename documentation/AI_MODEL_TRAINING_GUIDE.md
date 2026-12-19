# SafeSphere AI — Model Training Guide

## Required Models
| Model | Classes | Recommended Licence-Safe Architecture |
| :--- | :--- | :--- |
| **Person** | `person` | YOLOX-s / SSD-MobileNetV2 (Apache 2.0) |
| **Helmet** | `helmet`, `no_helmet`, `uncertain` | Separate crop classifier or detector (Apache 2.0) |
| **Safety Vest** | `safety_vest`, `no_vest`, `uncertain` | Separate crop classifier or detector (Apache 2.0) |
| **Fire** | `small_flame`, `large_flame`, `flame_like_distractor` | Dedicated multi-scale ONNX detector (Apache 2.0) |
| **Smoke** | `light_smoke`, `dense_smoke`, `smoke_like_distractor`, `uncertain` | Dedicated temporal/spatial ONNX model |
| **Vehicle** | `car`, `truck`, `forklift`, `industrial_vehicle` | YOLOX-s / SSD-MobileNetV2 (Apache 2.0) |

> Avoid AGPL/GPL model toolkits (such as Ultralytics YOLOv8) for commercial redistribution unless explicitly licensed.

## Dataset Hygiene Rules
1. Place datasets in `ai-engine/datasets/<model>/<version>/` with a `manifest.json` (template: `ai-engine/datasets/manifest.example.json`).
2. Record **source**, **licence**, and **written usage permission**.
3. Split strictly by **site / camera / recording session** — validate with `ai-engine/training/validate_dataset.py` (`detect_split_leakage`).
4. Never stage unsafe fire scenarios. Use licensed research datasets and approved footage only.
5. Never classify a person as a PPE violation when head/torso visibility is insufficient — use `uncertain`.

## Export & Metadata
Use `ai-engine/training/export_onnx.py` to generate `.meta.json` with SHA-256 checksum and run `verify_onnx_load()` before registering the model.
