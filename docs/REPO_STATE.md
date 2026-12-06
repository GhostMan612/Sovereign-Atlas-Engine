# Sovereign-Atlas-Engine — repo state snapshot

**Date:** 6 Dec 2026
**Generated from live state** (`gh api` / `gh pr list` / `gh issue list` / local clone at `origin/main`), not from memory.

## Head

- **Repo:** `GhostMan612/Sovereign-Atlas-Engine`
- **Main:** `ec1b005fb65d1ad9a7f769b8709c1b85dbd21bb4`
  (`docs: reconcile live CI, issue and release-hold state with the merged repo`)
- **Local clone:** `~/workspace/repos/Sovereign-Atlas-Engine` (checked out at `origin/main` for this snapshot; prior branch `docs/handbooks-geo-maplibre-2026-12-04` untouched)

## Open pull requests — 10, all drafts, all MERGEABLE

All ten are docs-only 10-pack handbook placements. None merged; Glenn is sole
merge authority.

| # | Title | Branch | State |
|---|-------|--------|-------|
| #18 | docs(handbooks): add Geo/MapLibre 10-Pack Masterbook (v1.2 Patched) | `docs/handbooks-geo-maplibre-2026-12-04` | draft, MERGEABLE |
| #19 | docs(handbooks): add Android Sensors / GNSS / CameraX 10-Pack Masterbook | `docs/handbooks-sensors-gnss-camerax-2026-12-04` | draft, MERGEABLE |
| #20 | docs(handbooks): add Git / CI-CD 10-Pack Masterbook | `docs/handbooks-git-cicd-10pack-2026-12-04` | draft, MERGEABLE |
| #21 | docs(handbooks): add Play Billing & Store Release 10-Pack Masterbook | `docs/handbooks-play-billing-release-10pack-2026-12-04` | draft, MERGEABLE |
| #22 | docs(handbooks): Offline Mesh / CRDT 10-Pack Masterbook (v1.1 Patched) | `docs/handbooks-offline-mesh-crdt-10pack-2026-12-04` | draft, MERGEABLE |
| #23 | docs(handbooks): Transit / GTFS Multimodal Routing 10-Pack Masterbook | `docs/handbooks-transit-gtfs-multimodal-routing-10pack-2026-12-04` | draft, MERGEABLE |
| #24 | docs(handbooks): add OSS Licensing / Compliance / SBOM 10-Pack Masterbook (v1.1 Patched) | `docs/handbooks-oss-licensing-compliance-sbom-10pack-2026-12-04` | draft, MERGEABLE |
| #25 | docs(handbooks): Multimedia / MediaStore / FFmpeg / Whisper 10-Pack Masterbook | `docs/handbooks-multimedia-mediastore-ffmpeg-whisper-10pack-2026-12-04` | draft, MERGEABLE |
| #26 | docs(handbooks): Android Background / Sensors / Thermal 10-Pack Masterbook (v1.1 Patched) | `docs/handbooks-android-background-sensors-thermal-10pack-2026-12-04` | draft, MERGEABLE |
| #27 | docs(handbooks): add Offline Backup / Restore / Encrypted Portability 10-Pack Masterbook | `docs/handbooks-offline-backup-restore-10pack-2026-12-05` | draft, MERGEABLE |

## Open issues — 3

- **#16 — `compliance(release): establish Meshtastic protobuf licensing disposition before SDK/APK distribution`.**
  A LEGAL question and the blocker before any SDK/APK distribution. Recorded
  here as open only. Never claim it resolved or resolvable from code.
- **#10 — `fix(release): make release job invocable and publish signed APK artifacts`.**
  Release job / signed APK. Open; the sole active workflow
  (`.github/workflows/atlas-ci-safe.yml`) has no release job.
- **#9 — `fix(mesh): implement genuine Meshtastic ToRadio/FromRadio envelopes for BLE and USB`.**
  Code landed; pending physical BLE+USB radio verification.

## Audit state

- **Geo adversarial audit, 4 Dec 2026 — NOT RECONCILED, no green light.**
  Audited main `ec1b005`, 4 tracks: 3 blockers / 29 majors / 35 minors —
  67 unique findings (72 raw, 5 cross-track duplicates merged).
  Report: `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`.
  30 consolidated draft PR plans (P1–P30); suggested first batch P1 + P2 + P4
  (the "map actually renders" batch). Six decisions needed from Glenn:
  G1 style model, G2 canonical pack directory, G3 glyph sourcing,
  G4 release-prep timing, G5 `addLayerBelow` device verdict, G6 build order.
  The audit was read-only — nothing committed, pushed, or PR'd by it.
- **No repo-specific audit reports landed for Atlas in Wave 5.** None are
  invented in this snapshot.

## Live catches — verified at main `ec1b005` on 6 Dec 2026

- **C15 — heading-up throttle still live.** `AndroidHeadingSource.kt:86`
  registers the rotation-vector sensor with `SensorManager.SENSOR_DELAY_UI`
  and there is no filtering/throttling in the heading path;
  `AtlasMap.kt:1043-1050` calls `rotateMap(map, -degrees)` on every heading
  event while heading-up is active. No deadband, no throttle.
- **Glyphs/sprites still `.keep`-only.**
  `apps/atlas-android/app/src/main/assets/glyphs/` and
  `apps/atlas-android/app/src/main/assets/sprites/` each contain only a
  0-byte `.keep` file. This is the exact state Geo D14's extended Pack 9 §4
  CI check is meant to fail on (see
  `docs/decisions/masterbook-closeout-2026-12-06.md`).
- **Known rendering trap (unchanged):** `style.addLayerBelow(layer, anchor)`
  has produced a layer that exists in `style.layers` and never paints; plain
  `addLayer` works. (G5 device verdict still open.)

## Closeout context

Masterbook buildout closed 6 Dec 2026: 60 sets across 13 repos, zero
book-sized Matrix gaps left. Glenn's six closeout calls are recorded in
`docs/decisions/masterbook-closeout-2026-12-06.md`; Geo D14 is the most
relevant to this repo. Code builds from here are Glenn-led from the side
chats; this snapshot is docs only.
