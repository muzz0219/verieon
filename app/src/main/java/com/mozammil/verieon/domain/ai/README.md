# domain/ai — Verieon Mind (Stage 3)

Reserved for the on-device recommendation engine ("Verieon Mind").

Planned contents (ARCHITECTURE.md §10):
- `OctaveMind.kt` — affinity scoring + mix building from local listening history.
- `AffinityStore.kt` — reads/writes the `ai_affinity` Room table.
- `AutoQueue.kt` — next-track picker used by `PlayerManager` when the queue ends.

Rules: everything runs on-device, no network calls, no listening data ever
leaves the phone. The `ai_events` log (written from Slice 2.2 onwards) is
what this module will learn from. Nothing here yet — Slice 2.1 only reserves
the package shape.
