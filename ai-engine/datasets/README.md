# SafeSphere AI — Datasets Directory

Organise legally licensed and explicitly permitted datasets by model and version:

- `person/v1/`
- `helmet/v1/` (`helmet`, `no_helmet`, `uncertain`)
- `safety_vest/v1/` (`safety_vest`, `no_vest`, `uncertain`)
- `fire/v1/` (`small_flame`, `large_flame`, `flame_like_distractor`)
- `smoke/v1/` (`light_smoke`, `dense_smoke`, `smoke_like_distractor`, `uncertain`)
- `vehicle/v1/` (`car`, `truck`, `forklift`, `industrial_vehicle`)

Each dataset directory must include a `manifest.json` based on `manifest.example.json` documenting source, licence, written usage permission, annotation format, class list, and site-grouped splits.
Do **not** commit raw customer videos or private factory footage to git.
