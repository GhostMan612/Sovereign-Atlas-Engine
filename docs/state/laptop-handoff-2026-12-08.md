# Sovereign-Atlas-Engine — laptop handoff (fleet order, 8 Dec 2026)

**Date:** 8 Dec 2026, ~14:30 CST
**Repo:** GhostMan612/Sovereign-Atlas-Engine
**Main at handoff:** `3d6d0ac52dd0a6bb4d53c2ac5057dd5c5a20d57f` — main CI run `48150553883` success.
**VM work exhausted.** Everything below is what the VM cannot do: device-only,
laptop-only (Gradle/Android SDK), workflow-scope (token lacks `workflow` scope),
or decision-gated (Glenn's call). Nothing here is guessed.

## What the VM finished this fleet run (8 Dec 2026)

| Turn | Work | Result |
|------|------|--------|
| 1 | Masterbook Codex Brain re-check (00:07) | NEED-NEW: Kotlin & Android 10-pack — placed, merged as PR #60 (`5f14e78e`) |
| 1–2 | State handoff PR #58 verified + merged | `644bba68`; `docs/state/` on main |
| 2 | 4-file foundation (soul/intent/memory/brain, 509 lines, Vision PR #47 pattern) | Merged as PR #61 (`ade99059`) |
| 3 | Brain re-check (02:44, 09:54) — Drive 64 sets + 1 zip, unchanged | NEEDS-UPDATE, NEED-NEW none |
| 3 | State refresh (REPO_STATE.md + state README header, `896dd7bd` → `ade99059`) | Merged as PR #62 (`69c846db`) |
| 4 | P26/P27/P28 triage | P28 test-rename half merged as PR #63 (`3d6d0ac5`); P27 pre-proof 23/23 green; P26 laptop-only |
| 5 | This handoff + living-repo placement | This PR (docs/state/ additions + REPO_STATE refresh to `3d6d0ac5`) |

Open PRs: **0**. Open issues: **#16, #10, #9**. Handbooks on main: **16 sets**.
Foundation (`soul.md` / `intent.md` / `memory.md` / `brain.md`) on main since #61.
`docs/state/` on main since #58 (49 files + index, plus the 3 files added in this PR).

## Living-repo rule (Glenn, 8 Dec 2026)

> Commit and push everything so the local laptop team can git pull and see exactly
> where the repo stands and pick up right where work left off — nothing essential
> stranded only in `~/workspace/`. Add the "life" to the repo: the fresh (or merged)
> artifact chain, the fresh sovereign council chain, and the fresh (or merged)
> quad-found 4-part .md files (soul.md, intent.md, memory.md, brain.md). EVERY push
> must include audit reports and docs and stuff — everything from local must be
> cloned to git.

Atlas status against the rule: quad-found files on main (#61); artifact chain
(`docs/state/` + specs + REA reports + this handoff) on main; audit reports on
main (adversarial audit + REA pass 2 in `docs/state/`). **Council chain: Atlas has
none** — the Sovereign Council Chain pilot lives in Pathfinder God (PR #111,
turn 1 staged). Do not claim Atlas has a council chain; that is a future
decision, not a missing file.

Full history of the rule: `docs/state/living-repo-self-aware-scan-2026-12-08.md`
(27 Glenn-authored mentions across 9 chats; first "live and self-aware repo"
6 Dec main chat; first "living repo" 7 Dec 23:38 Metro).

## Decisions owed (Glenn's call — spec, do not settle in a PR body)

- **Repo license.** Atlas has NO repo-level LICENSE file (license endpoint 404s).
  Gates REA auto-copy: copy ledger stays copied 0, rewritten 0, ideas-only 12/12
  until Glenn names a license. Candidates need his call; do not pick one.
- **G1 — KML style model (P12).** Per-feature properties + `match` expressions, or
  per-feature layers. Spec: `docs/state/atlas-reconciliation/specs/p12-kml-styles.md`.
  Strongest evidence: Organic Maps two-pass KML Style/StyleMap resolution (REA pass 2).
- **G3 — glyph/sprite sourcing (P7).** Generate at build time, vendor prebuilt files,
  or delete the `glyphs`/`sprite` keys and document labels as unsupported.
  Spec: `docs/state/atlas-reconciliation/specs/p07-glyphs-sprites.md`.
  Current state: `apps/atlas-android/app/src/main/assets/glyphs/` and `.../sprites/`
  each contain only a 0-byte `.keep` file; no `package.json` anywhere in the repo.
- **G4 — release-prep timing (P3/P24).** API 36, 16 KB alignment, R8 now or defer.
  Spec: `docs/state/atlas-reconciliation/specs/p03-target-api-36.md`.
  Release remains NO-GO on issue #16 regardless.
- **G5 — `addLayerBelow` device verdict (P20).** Repo comments disagree; one device
  check needed before migrating call sites. Spec:
  `docs/state/atlas-reconciliation/specs/p20-retire-addlayerbelow.md`.
- **Geo D14 adoption (incl. the D14 label collision).** Closeout decision requires
  pinning the glyph builder to an exact version in `package.json`, building Latin +
  extended ranges, and extending the Pack 9 §4 CI check to fail on `.keep`-only stubs.
  Where the pin lives is Glenn's call. The D14 label collision is named as open;
  its exact nature was not elaborated — do not invent it.
- **D11 throttle numbers (C15).** Book says 3°/5 Hz; audit says ~0.5–1°/10 Hz;
  REA consensus ~1°. C15 is live in code (`AndroidHeadingSource.kt:86`,
  `SENSOR_DELAY_UI`, no filtering; `AtlasMap.kt:1043-1050` rotates on every event).
- **Issue #16 — Meshtastic protobuf licensing.** Legal blocker before any SDK/APK
  distribution. Meshtastic app consumes `org.meshtastic:protobufs:2.8.3` as a Maven
  dependency under GPL-3.0; Geo v1.2 book has zero Meshtastic hits. Clean paths are
  go-GPL or stop depending on the artifact. Not resolvable from code.

## Workflow halves — Glenn's browser/laptop (token 404s on `.github/workflows/*`)

Exact patch text lives in the specs under `docs/state/atlas-reconciliation/specs/`.
Do NOT attempt to push workflow changes from the VM. For each, apply the patch,
then verify CI green on the PR head + mergeable/clean before merging (standing rule).

- **P24 workflow half** (`p24-workflow-half.md`): release-prep workflow work.
  NDK `28.2.13676358` (r28c) is pinned in code; the pin alone does not realign the
  prebuilt MapLibre `.so` — 16 KB proof is a laptop/device leg.
- **P25 workflow half** (`p25-workflow-half.md`): version-literal CI check.
  Note: `AtlasSdk.VERSION = "1.0.0"` in code while the artifact publishes 1.1.0.
- **P26 workflow half** (`p26-release-graphs-evidence.md`): add a CI step running
  `./gradlew atlasDistributionInventory` (read-only) + upload
  `build/reports/distribution/` (7-day retention, `if-no-files-found: error`).
  NEVER add `atlasDistributionGate` / `atlasSdkDistributionGate` to CI (fail-closed
  by design without trust env vars) and NEVER add trust env vars to CI to make
  the gate pass. Laptop pre-proof first (see below).
- **P27 workflow half** (`p27-publisher-ci.md`): new `independent-publisher` CI job —
  `pip install "cryptography>=45,<47"`, run `python -m unittest discover -s tests -v`
  with `working-directory: independent-publisher` (load-bearing — without it the
  suite errors on import). Pre-proof is GREEN on the VM (23/23, cryptography 46.0.7,
  Python 3.12.3, live main files). Caveat: under this VM's umask 0007, 4 handoff
  tests error (`handoff.py:41` rejects group-writable sources; temp files come out
  660). Under umask 0022 (CI default) it is 23/23 OK. Record one line about the
  umask in the PR body.
- **P28 workflow half** (`p28-ci-concurrency-cache-firewall.md`): top-level
  `concurrency: { group: ${{ github.workflow }}-${{ github.ref }}, cancel-in-progress: true }`;
  `actions/setup-gradle` caching in both Gradle jobs (keep `--no-build-cache
  --rerun-tasks` only where determinism is wanted — record the choice per step);
  dedicated firewall step `python3 tools/a4/workflow_release_firewall.py --root .`
  in the `verify` job. **In the same change, recompute the firewall BASELINE**
  (`python3 -c` with CRLF normalization — command in the spec §5) or the new
  firewall step fails on its first run. Current BASELINE (verified 8 Dec):
  `01b86d0de4b38db0410efb3554b100c515cadc893d2703932aab8c93ef30f8da`.
  The test-rename half already merged (#63). Concurrency live-proof (push twice,
  first run cancels) is not done — record as config-verified only if not live-proven.

## Laptop / Gradle legs (no Java/Android SDK on the VM)

Host gate (from `~/workspace/custom-skills/android_gradle_host_gate/SKILL.md`):
in every new PowerShell terminal set `JAVA_HOME` and `ANDROID_HOME` first; check
`JAVA_HOME` exists on the laptop before running; run `.\gradlew.bat` from
`apps/atlas-android`.

```powershell
cd apps/atlas-android
.\gradlew.bat :atlas-sdk:test :sdk-consumer:test :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest --console=plain --continue --stacktrace --rerun-tasks --no-build-cache
```

- **P26 pre-proof + regeneration:** run `.\gradlew.bat atlasDistributionInventory
  --console=plain --stacktrace`, confirm it succeeds and produces `sdk.json` /
  `play.json` / `enterprise.json` under `apps/atlas-android/build/reports/distribution/`.
  Copy the three fresh files over
  `docs/atlas-production/evidence/dependency-inventories/{sdk,play,enterprise}.json`,
  diff against the committed ones, record the scale of the drift (audit expects
  roughly sdk 7→14 artifacts, play/enterprise 149→192 Maven artifacts per the
  `ea9f03d` licensing audit — record actual numbers, do not assume them) and the
  generating commit. If the task fails on the laptop, stop and report the exact
  Gradle error — that is a P26 finding. Then verify the uploaded inventories match
  the checked-in ones (download the `ci-distribution-inventories` artifact and diff).
- **Gradle host gate + 16 KB alignment proof + minified release build** (P3).
- **Issue #10:** release job invocable + signed APK artifacts. The sole active
  workflow (`.github/workflows/atlas-ci-safe.yml`) has no release job.
- **Splash cold-start / rotation check** (PR #59 Layer 1) on Moto G.
- **Local clone resync:** `~/workspace/repos/Sovereign-Atlas-Engine` was at `a937bd2`
  at last check (7 Dec); remote main is `3d6d0ac5`. Pull, do not force-push main.

## Device legs (Moto G 5G 2025, Android 16)

- **Issue #9:** physical BLE + USB radio verification of the genuine Meshtastic
  ToRadio/FromRadio envelopes. Code landed; radio verification pending.
  Spec: `docs/state/atlas-reconciliation/specs/issue-09-radio-verification.md`.
- **G5:** `addLayerBelow` device verdict (one device check before migrating call sites).
- **MapLibre rendering, tile loopback, heading (C15/D11), splash cold-start/rotation**
  checks on the device. The tile-cache loopback 404s (B2) were fixed by P1/PR #45
  after G2; device proof is still owed.

## Decision-gated P-plans (specs on main, code not started)

- **P3** (needs G4 + workflow half): target API 36, 16 KB, R8.
- **P7** (needs G3): glyphs/sprites sourcing.
- **P12** (needs G1): KML style model.
- **P20** (needs G5 device verdict): retire `addLayerBelow`.
- All other P-plans (P1, P2, P4–P6, P8–P11, P13–P19, P21–P23, P24/P25 Gradle halves,
  P29, P30) are merged. P26/P27/P28 are the workflow/pre-proof items above.

## Masterbook state (8 Dec 2026)

- Drive "coding cheat sheets": 64 sets + 1 zip, unchanged all day (checked 00:07,
  02:44, 09:54). Verdict: **NEEDS-UPDATE, NEED-NEW none.** Nothing to place.
- Stale, still open: Geo D14 glyph gate; Meshtastic licensing absent from the Geo
  book; QA D15 non-compliance — `docs/qa/` has zero entries (D15: one JSON file
  per run at `docs/qa/runs/<date>_<sha>.json`, status pass | fail | flaky |
  quarantined). First QA run file is a laptop/CI leg, not a placement.
- Firebase (`FirestoreSyncProvider.kt`): one live file, zero dedicated brain
  coverage, appendix-sized at most — Glenn's decision, not a book commission.

## Standing rules (do not re-litigate)

- Merge only after CI is verified green on the PR head AND the PR is
  MERGEABLE/CLEAN; mark drafts ready first (`gh pr ready`); squash-merge
  (`gh pr merge --squash` — raw REST merge/ready endpoints 404 on this token);
  prune only after confirming the merge, as a separate step, never chained.
  Red stays open. Never `--admin`, never force-push main.
- Execution-risk flag is a hard stop for that action: stop cleanly, do not retry
  or route around it, report exactly what tripped and the resume point.
- Decision-grade choices are specced with options + a recommendation, never
  settled inside a PR body. Do not guess Glenn's decisions.
- GGUF canonical (all Sovereign Android apps): `Documents/.Sovereign_GGUFs`
  (`/storage/emulated/0/Documents/.Sovereign_GGUFs`), via SAF, never the storage
  root. Capital-D `Documents` — lowercase is a different directory. Atlas has no
  on-device GGUF usage; any future on-device model work adopts the shared-store
  spec from the start.
- Release hold: ruleset `27326190` ("Release hold - freeze main") verified
  `disabled` 6 Dec 2026. Tag ruleset `27326032` remains active — do not touch.
- Audit: Geo/MapLibre adversarial audit, 4 Dec 2026 — **NOT RECONCILED**
  (3 blockers / 29 majors / 35 minors, 67 unique findings). Report:
  `docs/state/sovereign-atlas-adversarial-audit-2026-12-04.md`.
