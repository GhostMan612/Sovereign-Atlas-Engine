# Sovereign-Atlas-Engine — repo state snapshot

**Date:** 7 Dec 2026
**Generated from live state** (`gh api` / `gh pr list` / `gh issue list` / local clone at `origin/main`), not from memory.

## Head

- **Repo:** `GhostMan612/Sovereign-Atlas-Engine`
- **Main:** `896dd7bd65ae0f6af2a98a8a7f8a5803f787b69e`
  (`docs(knowledge-base): closeout decisions + repo state snapshot (2026-12-06) (#28)`)
- **Local clone:** `~/workspace/repos/Sovereign-Atlas-Engine` (main `a937bd2` before #28; resync owed after this merge)
- **Main CI:** run `47743752673` on `a937bd2` succeeded 6 Dec 2026; run `47944312170` on `896dd7bd` in progress at snapshot time — re-verify before treating main as green.

## Merge rule (standing, Glenn, 7 Dec 2026 ~17:17 CST)

All green PRs are authorized for auto-merge + auto-prune. Green means CI
verified green on the PR head AND the PR is MERGEABLE/CLEAN — never on
"no run yet", never on a stale green from an older head. A green draft is
marked ready for review first, then squash-merged. Prune the branch only
after confirming the merge succeeded, as a separate step, never chained.
Red stays open. This supersedes the earlier per-PR approval posture and
lifts the "no merges" guardrail for REA copy PRs. Repos with no CI have
nothing verifiably green, so nothing merges there until CI exists.

## Open pull requests — 0

PR #28 (closeout decisions + this snapshot) merged 7 Dec 2026 as `896dd7bd`;
its branch `docs/knowledge-base-2026-12-06` was auto-deleted on merge
(verified absent). No open PRs remain.

## Handbooks on main — 15 sets

All 15 brain sets assessed as needed for this repo are on main
(`docs/handbooks/`, 15 PDFs, README 48,943 bytes / 219 lines at `a937bd2`):

Geo/MapLibre, Android Sensors/GNSS/CameraX, Git/CI-CD, Play Billing &
Store Release, Offline Mesh/CRDT v1.1, Transit/GTFS, OSS Licensing/
Compliance/SBOM v1.1, Multimedia/MediaStore/FFmpeg/Whisper, Android
Background/Sensors/Thermal v1.1, Offline Backup/Restore/Encrypted
Portability, Jetpack Compose, SQL/SQLite, Testing & QA v1.2 Patched,
Android Gradle/KTS/NDK/16 KB, Android Security Hardening.

Merge history: 33/34 PRs in merge run 1 (6 Dec, `ec1b005` → `2dbadf6`),
5 handbook PRs #52–#56 in merge run 2 (`2dbadf6` → `a937bd2`), #28
(`a937bd2` → `896dd7bd`). Only #28 was held, pending the go-ahead this
snapshot's merge relied on.

## Open issues — 3

- **#16 — `compliance(release): establish Meshtastic protobuf licensing disposition before SDK/APK distribution`.**
  A LEGAL question and the blocker before any SDK/APK distribution. Recorded
  here as open only. Never claim it resolved or resolvable from code.
  REA pass 1 (7 Dec) found the Meshtastic app consumes the protobufs as a
  Maven artifact under GPL-3.0; clean paths remain go-GPL or stop depending
  on the artifact. Not a resolution — still Glenn's call.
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
  30 consolidated plans (P1–P30). Merged as code: P1 #45, P2 #32, P4 #29,
  P5 #36, P6 #39, P8 #35, P9 #42, P10 #46, P11 #31, P13 #34, P14 #37,
  P15 #38, P16 #40, P17 #43, P18 #44, P19 #48, P21 #41, P22 #33, P23 #50,
  P29 #30, P30 #51, P24 Gradle half #47, P25 Gradle half #49.
  Still specced / gated: P3 (needs G4 + workflow half), P7 (needs G3),
  P12 (needs G1), P20 (needs G5 device verdict), P24/P25 workflow halves,
  P26, P27, P28. Specs: `~/workspace/atlas-reconciliation/specs/`.
- **Decisions:** G2 DECIDED (canonical MBTiles dir is external
  `getExternalFilesDir("mbtiles")`, migration copies from internal
  `filesDir/offline_packs`). G1 (KML style model), G3 (glyph/sprite
  sourcing), G4 (release-prep timing), G5 (`addLayerBelow` device verdict)
  still open — Glenn's call, specced not guessed.
- **No local Gradle host gate has run on this VM** (no Java/Android SDK);
  Kotlin verification has been CI plus code review. The GitHub token cannot
  modify `.github/workflows/*`; workflow changes need Glenn's browser/laptop.

## REA (reverse-engineering analysis)

- **Pass 1 DONE 7 Dec 2026:** top 10 ranked + first pass on top 3
  (OsmAnd, Organic Maps, Meshtastic app). Report:
  `~/workspace/atlas-rea/REA-top10-and-top3-first-pass-2026-12-07.md`;
  notes + read-only clones under `~/workspace/atlas-rea/`.
  Headline: three independent ~1° heading-deadband confirmations (C15 /
  D11 numbers call); Organic Maps two-pass KML style model is the shape
  for G1; OM `DepthLayer` enum is the shape for G5; no candidate answers
  G3. Nothing copied into the repo; building gated on Glenn's go.
- **Pass 2 IN FLIGHT (dispatched 7 Dec ~12:49 CST):** top 12 deep,
  decomp-REA into clean rooms under `~/workspace/rea-cleanrooms/atlas-engine/`
  (Glenn decision B, 12:26–12:27 CST). Report to
  `~/workspace/your_files/atlas-engine-rea-pass-2-2026-12-07.md`.
- **Auto-copy authorized 7 Dec ~14:37 CST (global, scope §8):**
  differentiators first, GUI/UI/UX second; permissive only with
  attribution; GPL/AGPL and proprietary as clean-room spec only; each copy
  its own draft PR; merges under the standing rule above. Queued behind the
  pass-2 report landing.

## GGUF

- Atlas has **no on-device GGUF usage** (verified 6 Dec 2026; Ollama is
  server-side). Canonical shared store for ALL Sovereign Android apps is
  `Documents/.Sovereign_GGUFs` (`/storage/emulated/0/Documents/.Sovereign_GGUFs`),
  via SAF, never the storage root — confirmed as a standing rule 7 Dec
  ~16:52 CST; the root location was reversed 6 Dec and is not to be
  re-proposed. If Atlas ever adopts the shared store, that is the path.

## Release hold

- Ruleset `27326190` ("Release hold - freeze main") verified `disabled`
  6 Dec 2026; the freeze is lifted. Tag ruleset `27326032` remains active
  and must not be touched.

## Live catches — verified at main `ec1b005` on 6 Dec 2026, unchanged since (no code merges after)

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
relevant to this repo. Firebase (`FirestoreSyncProvider.kt`) remains an
open read: one live file, zero dedicated brain coverage, appendix-sized
at most — Glenn's decision, not a book commission.
