# SafeSphere AI — PPE Dataset Requirements

This document specifies the labelled image/video dataset required to train and evaluate helmet and safety-vest detection models for Indian factories and warehouses.

> **Important:** Do not claim detection accuracy before evaluating on a held-out real-site test set.

## Classes & Minimum Image Counts

| Class | Label | Recommended Train | Recommended Val | Recommended Test | Notes |
| :--- | :--- | ---: | ---: | ---: | :--- |
| Person wearing helmet | `helmet` | 2,500 | 400 | 400 | Multiple colours (white, yellow, blue, red, green) |
| Person without helmet | `no_helmet` | 2,500 | 400 | 400 | Bare head, caps, turbans, hoods |
| Person wearing high-vis vest | `safety_vest` | 2,500 | 400 | 400 | Neon yellow/orange, reflective strips, dusty/worn |
| Person without vest | `no_vest` | 2,500 | 400 | 400 | Shirts, jackets, kurtas, dark clothing |
| Full-body person | `person` | 4,000 | 600 | 600 | Standing, bending, crouching, partial occlusion |

## Environmental Diversity Required
- **Camera angles**: Overhead CCTV (3–6 m height), angled gate cameras, wide warehouse aisles.
- **Lighting**: Bright daylight, warehouse LED, low-light night shifts, glare/backlight at loading bays.
- **Conditions**: Dust, fog, rain at outdoor gates, crowded shift-change scenes, welding flash.
- **Privacy**: Blur or exclude faces when storing dataset snapshots if required by customer policy.

## Annotation Format
- Bounding boxes in **YOLO or COCO JSON** normalized coordinates.
- Split **by site / camera**, never randomly across adjacent video frames (prevents data leakage).
