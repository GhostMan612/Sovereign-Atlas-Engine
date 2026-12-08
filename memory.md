<!-- Genesis: new file, 8 Dec 2026 — Sovereign-Atlas-Engine repo-root cognitive file, 4-file protocol (pilot: Vision-Engine PR #47). -->
# memory.md — Sovereign-Atlas-Engine

**What this file is.** Atlas's repo-root cognitive file under the
4-file Cognitive Root Protocol. A compact snapshot of verified state:
main SHA, test counts, open audit items, hardware quirks, post-mortems.
Updated post-merge or on a milestone — not on every PR. Distinct from
the Codex Brain skill and from the Drive "coding cheat sheets" folder.
If this file disagrees with `RULES.md`, `RULES.md` wins.

**Snapshot date:** 8 Dec 2026. Main verified live ~03:00 CST.

**For changing state, read `docs/state/README.md`** (on main since #58 merged 8 Dec; its content describes main `896dd7bd`/`1a63b17` — re-verify before citing, refresh owed) and `docs/REPO_STATE.md` (on main, but also stale: it describes main `896dd7bd`). Open-PR
states, CI results, and the decision list go stale within hours; they
live there, not here. This file carries only the slow-moving facts.

## Verified main

- Main: `644bba68` — "docs(state): place inventoried state-handoff snapshot (2026-12-07) (#58)", squash-merged 8 Dec 2026 ~02:56 CST under Glenn's auto-merge order (CI run `47959319206` success on head `4364c46`, MERGEABLE/CLEAN; branch auto-deleted, verified absent). Prior merge: `5f14e78e` (#60, Kotlin & Android 10-pack, 8 Dec ~00:24 CST).
- Main CI run `48024419474` on `644bba68` in progress at snapshot time; last completed main run `48002195487` (on `5f14e78e`): success.
- 16 handbook PDFs on main + `docs/handbooks/README.md`. 0 open PRs. 3 open issues (#16, #10, #9).
- Freeze ruleset `27326190` ("Release hold - freeze main") verified
  `disabled` 6 Dec 2026 after Glenn authorized lifting it. Tag ruleset
  `27326032` ("Release hold - protect tags") remains active — do not
  touch it.

## Test counts (verified from main's tree, 8 Dec 2026)

- Unit tests: **135 `*Test.kt` files** under `src/test/` on main
  (tree count). Instrumented tests: **1 file**
  (`MeasurePanelTest.kt` under `src/androidTest/`). Total Kotlin
  on main: **349 `.kt` files**. Re-verify counts before citing in a
  gate.
- CI (`.github/workflows/atlas-ci-safe.yml`, jobs `verify` +
  `sdk-consumer-maven`): `./gradlew :atlas-sdk:test :sdk-consumer:test
  :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest`,
  `python3 -B -m unittest discover -s tools/a4/tests`, and
  `./gradlew atlasDistributionGateTest`. CI never runs a device.
  A green CI run proves unit-test behavior only — the laptop Gradle
  gate + Moto G device checks are the acceptance authority for
  device behavior.

## Open audit items (4 Dec program; verdict NOT RECONCILED)

- **67 findings: 3 blocker / 29 major / 35 minor.** Detail in the
  adversarial audit (`~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`)
  and the on-repo copy in `docs/state/` (on main since #58).
- Blockers, then vs now: B2 (two pack directories) fixed by P1 (#45);
  C1 (`BLANK_STYLE_TERRAIN` referenced nonexistent terrain source
  `atlas-dem`) fixed by P2 (#32); D1 (targetSdk/compileSdk 35, no
  minified release, no 16 KB proof) still open — P3, blocked on G4.
- Sharpest open items: D1; C15 heading-up throttle live in code
  (`AndroidHeadingSource.kt:86` still `SENSOR_DELAY_UI` with zero
  filtering; `AtlasMap.kt:1042–1052` still calls `rotateMap` on every
  heading event); G3 glyph/sprite sourcing (`assets/glyphs/` +
  `assets/sprites/` still `.keep`-only, no `package.json` anywhere);
  #16 Meshtastic licensing (distribution blocker); G1 KML style
  model; G5 `addLayerBelow` device verdict.
- Sound areas — do not re-litigate without new evidence: P1/P2/P4
  fixes; G2 external MBTiles dir; the lenient KML parser; the
  splash Layers 2+3 (already built before #59 added Layer 1).

## Hardware quirks

- **Moto G 5G (2025, Android 16)** — the requirement device. Zero
  device evidence on it yet: cold-start, heading, map loopback,
  G5 verdict, splash check all owed. Do not claim Moto G coverage.
- **This VM has no Java/Android SDK and no device.** Kotlin
  verification here is CI + code review only. Flutter 3.47.7 exists
  at `~/workspace/flutter-sdk/flutter/bin/flutter` on the VM, but
  Atlas has no Flutter code — it is irrelevant here.
- `/tmp` on this VM is wiped mid-task and nearly full — keep working
  files under `~/workspace/`, never `/tmp`.

## Post-mortems (durable lessons, earned the hard way)

1. **Never chain a branch delete after a merge.** 4 Dec 2026: a failed
   draft-PR merge was followed by the chained delete, which removed
   PR #23's head branch and auto-closed the PR. Restored from
   `pull/23/head` and reopened. Prune only after confirming the merge
   succeeded, as a separate step.
2. **The raw REST merge/ready endpoints 404 on this token.** PR #28
   (`ready_for_review`) and PR #60 (merge) both 404'd while clean
   and green. Use `gh pr ready N` + `gh pr merge --squash` — both
   worked on the same PRs immediately after.
3. **Handbook PRs collide on `docs/handbooks/README.md`.** Only the
   first merges cleanly; the rest need rebase + cumulative README
   handling. That is the known pattern, not a new problem.
4. **Draft PRs cannot merge via the API.** Mark ready first
   (`gh pr ready N`), then squash-merge.
5. **The token cannot touch `.github/workflows/*`.** Tree creation
   404s on those entries while identical calls succeed elsewhere.
   Workflow edits need Glenn's browser/laptop.
6. **Git Data API: build JSON payloads in files, pass with
   `gh api --input`.** `-F tree[][mode]` does not nest the array —
   tree creation 422s. Payload files live under `~/workspace/`,
   never `/tmp`.

## Decisions still Glenn's (do not settle in a PR body)

- **Repo license** — no LICENSE file on main (license endpoint 404s).
  Gates every REA copy. Atlas is all-rights-reserved by default.
- **G1** KML style model (gates P12). **G3** glyph/sprite sourcing
  (gates P7). **G4** release-prep timing (gates P3/P24). **G5**
  `addLayerBelow` device verdict (gates P20).
- **Geo D14** glyph CLI adoption (pin version first, ranges,
  fontstack, job location; write the Pack 9 §4 gate extension) and
  the **D14 label collision** — both open.
- **D11** throttle numbers: book 3°/5 Hz vs audit ~0.5–1°/10 Hz vs
  REA ~1° consensus — device-verified either way.
- **Issue #16** Meshtastic licensing — legal, not a code decision.
- Full list with options: the spec pack
  (`~/workspace/atlas-reconciliation/specs/`) and
  `docs/decisions/masterbook-closeout-2026-12-06.md` (on main).

## Standing rules (pointers, not copies)

- Shared GGUF store: `Documents/.Sovereign_GGUFs` via SAF, never
  storage root. Atlas has zero on-device GGUF surface.
- Merge rule: green CI on the head + MERGEABLE/CLEAN, drafts ready
  first, squash-merge, prune after confirming, red stays open.
  `gh pr ready` + `gh pr merge --squash` — never the raw REST
  endpoints, never `--admin`, never force-push main.
- QA D15: one JSON per run at `docs/qa/runs/<date>_<sha>.json` —
  decided, not yet complied with on main.
