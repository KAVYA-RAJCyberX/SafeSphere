# SafeSphere AI — Accuracy Evaluation Framework

Structure for evaluating real, permitted factory footage once collected.

## Usage
```bash
python tests/evaluation/evaluate_accuracy.py \
  --labels tests/evaluation/labels.example.json \
  --predictions path/to/predictions.json \
  --output tests/evaluation/accuracy_report.md
```

## Outputs
- Precision and Recall per event type
- False positives per camera per hour
- Average detection latency (seconds) per event type

> **Important:** Do not claim or share detection accuracy with customers until evaluated on real, permitted factory footage and reviewed by a safety professional.
