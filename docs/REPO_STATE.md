# Sovereign-Atlas-Engine — repo state snapshot

**Date:** 8 Dec 2026
**Generated from live state** (`gh api`), not from memory. Refresh of the 7 Dec snapshot (which described main `896dd7bd`); this version describes main `3d6d0ac5` (refresh 2, after PR #63).

## Head

- **Repo:** `GhostMan612/Sovereign-Atlas-Engine`
- **Main:** `3d6d0ac52dd0a6bb4d53c2ac5057dd5c5a20d57f`
  (`test(a4): rename atlas.yaml fixtures to atlas-ci-safe.yml (P28 half) (#63)`)
- **Local clone:** `~/workspace/repos/Sovereign-Atlas-Engine` (main `a937bd2` at last check 7 Dec 2026; resync owed after the merges below)
- **Main CI:** run `48150553883` on `3d6d0ac5` succeeded 8 Dec 2026 (verified live ~14:26 CST).

## Merge rule (standing, Glenn, 7 Dec 2026 ~17:17 CST)

All green PRs are authorized for auto-merge + auto-prune. Green means CI
verified green on the PR head AND the PR is MERGEABLE/CLEAN — never on
"no run yet", never on a stale green from an older head. A green draft is
marked ready for review first, then squash-merged. Prune the branch only
after confirming the merge succeeded, as a separate step, never chained.
Red stays open. This supersedes the earlier per-PR approval posture and
lifts the "no merges" guardrail for REA copy PRs. Repos with no CI have
nothing verifiably green, so nothing merges there until CI exists.
Merges run through `gh pr ready` + `gh pr merge --squash` — the raw REST
merge/ready endpoints 404 on this token.

## Open pull requests — 0

No open PRs. Merged since the 7 Dec snapshot: #57 (REPO_STATE refresh,
`1a63b173`), #59 (splash Layer 1, `5b6a86f`), #60 (Kotlin & Android
10-Pack handbook, `5f14e78e`), #58 (state handoff, `644bba68`), #61
(4-file foundation, `ade99059`), #62 (state refresh, `69c846db`),
#63 (P28 test-rename half, `3d6d0ac5`). All branches auto-deleted on merge
(verified absent).

## Handbooks on main — 16 sets

All 16 brain sets assessed as needed for this repo are on main
(`docs/handbooks/`, 16 PDFs, README 50,311 bytes / 227 lines at `3d6d0ac5`):

Geo/MapLibre v1.2, Android Sensors/GNSS/CameraX, Git/CI-CD, Play Billing &
Store Release, Offline Mesh/CRDT v1.1, Transit/GTFS, OSS Licensing/
Compliance/SBOM v1.1, Multimedia/MediaStore/FFmpeg/Whisper, Android
Background/Sensors/Thermal v1.1, Offline Backup/Restore/Encrypted
Portability, Jetpack Compose, SQL/SQLite, Testing & QA v1.2 Patched,
Android Gradle/KTS/NDK/16 KB, Android Security Hardening, Kotlin &
Android 10-Pack.

Merge history: 33/34 PRs in merge run 1 (6 Dec, `ec1b005` → `2dbadf6`),
5 handbook PRs #52–#56 in merge run 2 (`2dbadf6` → `a937bd2`), #28
(`a937bd2` → `896dd7bd`), #57 (`896dd7bd` → `1a63b173`), #59
(`1a63b173` → `5b6a86f`), #60 (`5b6a86f` → `5f14e78e`), #58
(`5f14e78e` → `644bba68`), #61 (`644bba68` → `ade99059`),
#62 (`ade99059` → `69c846db`), #63 (`69c846db` → `3d6d0ac5`).

## P26 / P27 / P28 triage (8 Dec 2026, fleet order turn 4)

- **P28 test-rename half merged as #63.** 6 `atlas.yaml` fixtures →
  `atlas-ci-safe.yml` in `tools/a4/tests/test_workflow_release_firewall.py`;
  A4 suite 12/12 before and after, live main files. Workflow half
  (concurrency, setup-gradle caching, firewall step, BASELINE update) is
  Glenn-applies — spec `docs/state/atlas-reconciliation/specs/p28-ci-concurrency-cache-firewall.md`.
  Firewall BASELINE re-verified 8 Dec: `01b86d0d...` exact match to recorded.
- **P27 pre-proof GREEN on the VM:** publisher suite 23/23 (cryptography 46.0.7,
  Python 3.12.3, live main files). 4 handoff errors under the VM's umask 0007
  are environmental (`handoff.py:41` rejects group-writable sources); umask 0022
  (CI default) passes. Workflow job is Glenn-applies.
- **P26 laptop-only:** inventory step + regeneration need Gradle + Android SDK.
  Real gate never runs in CI (fail-closed by design).
- Status note: `docs/state/atlas-reconciliation/p26-p27-p28-status-2026-12-08.md`.

## Living-repo rule (Glenn, 8 Dec 2026)

Commit and push everything so the local laptop team can git pull and see exactly
where the repo stands and pick up right where work left off — nothing essential
stranded only in `~/workspace/`. The "life": fresh (or merged) artifact chain,
fresh sovereign council chain, fresh (or merged) quad-found 4-part .md files,
and EVERY push includes audit reports and docs. Atlas: quad-found files on main
(#61); artifact chain (`docs/state/` + specs + REA reports + laptop handoff) on
main; audit reports on main. **Council chain: Atlas has none** — the pilot lives
in Pathfinder God (PR #111). Full history:
`docs/state/living-repo-self-aware-scan-2026-12-08.md`.

## Laptop handoff (8 Dec 2026)

`docs/state/laptop-handoff-2026-12-08.md` — VM work exhausted; everything the VM
cannot do (device, laptop/Gradle, workflow-scope, decision-gated) is specced there
with exact paths, commands, refs, acceptance criteria, and verification.

## 4-file foundation — on main

`soul.md`, `intent.md`, `memory.md`, `brain.md` at the repo root (PR #61,
509 lines, Vision PR #47 pilot pattern, Atlas-specific). The files point
at real state (`docs/state/`, live PRs, real decisions) rather than
duplicating it; the loop comes from running, not from the files.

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
  Report: `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
  and the on-repo copy in `docs/state/`.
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
- **Pass 2 DONE 7 Dec 2026:** top 12 deep, decomp-REA into clean rooms
  under `~/workspace/rea-cleanrooms/atlas-engine/` (Glenn decision B).
  Report: `~/workspace/your_files/atlas-engine-rea-pass-2-2026-12-07.md`
  and the on-repo copy in `docs/state/`.
- **Auto-copy:** authorized globally 7 Dec ~14:37 CST, but BLOCKED for
  Atlas on the repo-license call — Atlas has no repo-level LICENSE file
  (license endpoint 404s), so the copy ledger stays copied 0, rewritten 0,
  ideas-only 12/12 until Glenn names a license.

## Masterbook check-ins (8 Dec 2026)

- **00:07 CST — NEED-NEW + NEEDS-UPDATE.** Missing set: Kotlin & Android
  10-pack (placed as PR #60, merged). Stale: Geo D14 glyph gate,
  Meshtastic absent from the Geo book, QA D15 non-compliance.
- **02:44 CST — NEEDS-UPDATE, NEED-NEW none.** Drive re-listed live:
  64 sets + 1 zip, unchanged since 00:07. Nothing newly missing, no new
  placements. The three staleness items stand.
- **09:54 CST — NEEDS-UPDATE, NEED-NEW none.** Drive re-listed live:
  64 sets + 1 zip, still unchanged. Same three staleness items.

## GGUF

- Atlas has **no on-device GGUF usage** (verified 6 Dec 2026; Ollama is
  server-side). Canonical shared store for ALL Sovereign Android apps is
  `Documents/.Sovereign_GGUFs` (`/storage/emulated/0/Documents/.Sovereign_GGUFs`),
  via SAF, never the storage root — confirmed as a standing rule 7 Dec
  ~16:52 CST; the root location was reversed 6 Dec and is not to be
  re-proposed. If Atlas ever adopts the shared store, that is the path.
  (Note: the path is capital-D `Documents` — lowercase `documents` is a
  different directory on Android.)

## Release hold

- Ruleset `27326190` ("Release hold - freeze main") verified `disabled`
  6 Dec 2026; the freeze is lifted. Tag ruleset `27326032` remains active
  and must not be touched.

## Live catches — verified at main `ec1b005` on 6 Dec 2026, re-verified live 8 Dec 2026

- **C15 — heading-up throttle still live.** `AndroidHeadingSource.kt:86`
  registers the rotation-vector sensor with `SensorManager.SENSOR_DELAY_UI`
  and there is no filtering/throttling in the heading path;
  `AtlasMap.kt:1043-1050` calls `rotateMap(map, -degrees)` on every heading
  event while heading-up is active. No deadband, no throttle. D11 numbers
  (book 3°/5 Hz vs audit ~0.5–1°/10 Hz vs REA ~1° consensus) still Glenn's
  call.
- **Glyphs/sprites still `.keep`-only.** `apps/atlas-android/app/src/main/assets/glyphs/` and
  `apps/atlas-android/app/src/main/assets/sprites/` each contain only a
  0-byte `.keep` file (verified in the main tree 8 Dec). This is the exact
  state Geo D14's extended Pack 9 §4 CI check is meant to fail on (see
  `docs/decisions/masterbook-closeout-2026-12-06.md`). No `package.json`
  exists anywhere in the repo.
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
