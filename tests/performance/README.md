# SafeSphere AI — Performance & Load Testing

Simulates **10, 25, and 50 RTSP streams** via `ffmpeg` into MediaMTX and captures CPU, RAM, GPU, per-stream FPS, and alert latency into a Markdown report.

## Prerequisites
- Running MediaMTX (`rtsp://localhost:8554`)
- `ffmpeg` installed on `PATH`
- Python 3.11 with `psutil`

## Run
```bash
python tests/performance/load_test.py --video ai-engine/sample_walk.mp4 --tiers 10,25,50 --duration 30 --output tests/performance/load_test_report.md
```

*Do not publish pass/fail targets or capacity claims until measured on target hardware.*
