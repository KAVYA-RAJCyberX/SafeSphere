# SafeSphere AI — Model Evaluation Guide

## Metrics Reported Per Class
For every model (`person`, `helmet`, `safety_vest`, `fire`, `smoke`, `vehicle`), measure on a **held-out real-site test set**:
- Precision, Recall, F1 score, mAP (for detection models)
- **False-negative rate** (prominently reported for safety-critical events)
- False-positive rate per camera per hour
- Inference latency (ms), FPS, CPU %, RAM %, and GPU %

## Small-Flame Evaluation Protocol
Use `ai-engine/training/small_flame_eval.py` to report `small_flame` and `large_flame` separately across:
- Flame pixel size, camera distance, resolution, FPS, lighting, background clutter, motion blur, compression, and occlusion.
- Classification tiers:
  - `CONFIRMED_DETECTION` (high confidence across multiple frames)
  - `CANDIDATE_REQUIRING_VERIFICATION` (high-priority single-frame observation — never silently suppressed)
  - `UNCERTAIN_OBSERVATION`
  - `NO_DETECTION`

> **Review gate:** Do not claim detection accuracy to customers until evaluated on real, permitted factory footage and reviewed by a qualified safety professional.
