<!-- Genesis: new file, 8 Dec 2026 — Sovereign-Atlas-Engine repo-root cognitive file, 4-file protocol (pilot: Vision-Engine PR #47). -->
# intent.md — Sovereign-Atlas-Engine

**What this file is.** Atlas's repo-root cognitive file under the
4-file Cognitive Root Protocol. The north star, the locked decisions, the
active milestone and its Work Orders, and the explicit non-goals. Updated
per milestone or decision lock; finished phases move to history, not to
the bin. Distinct from the Codex Brain skill and from the Drive "coding
cheat sheets" folder. If this file disagrees with `RULES.md`, `RULES.md`
wins.

## North star

Finish the offline atlas. MBTiles basemap + KML overlay that works with
zero network, tactical pins / waypoints / tracks, line-of-sight and
viewshed, mesh comms to real radios — and a release that can ship once
issue #16 is resolved. Nothing ships on a claim the gates did not prove.

## Where the product stands (verified live 8 Dec 2026 ~03:00 CST)

- Main: `644bba68` ("docs(state): place inventoried state-handoff snapshot (2026-12-07) (#58)", squash-merged 8 Dec ~02:56 CST under Glenn's auto-merge order). Main CI run `48024419474` on `644bba68` in progress at snapshot time; last completed main run `48002195487` (on `5f14e78e`) success.
- Handbooks: 16 PDFs on main + `docs/handbooks/README.md` (50,311
  bytes, 16 sets). Zero open handbook PRs.
- Open PRs: zero. #58 merged as `644bba68`; its snapshot content describes main `896dd7bd`/`1a63b17`, two merges behind — a refresh is owed before it can be treated as current.
- Open issues: #16 Meshtastic protobuf licensing (distribution
  blocker, legal); #10 release job invocable + signed APK artifacts;
  #9 Meshtastic ToRadio/FromRadio envelopes (code landed, physical
  BLE+USB radio verification pending).
- Splash: Layer 1 merged (#59, 7 Dec). Laptop Gradle gate + Moto G
  cold-start check still owed.

## Locked decisions

- **G2 — MBTiles dir is EXTERNAL** `getExternalFilesDir("mbtiles")`.
  Decided 6 Dec 2026. Not revisited without new evidence.
- **G6 — build P1, P2, and P4 first.** Confirmed 6 Dec 2026 (all three
  merged).
- **QA D15 — one JSON file per QA run** at
  `docs/qa/runs/<date>_<sha>.json`; status `pass | fail | flaky |
  quarantined`. Settled by Glenn, 6 Dec 2026. **Non-compliant on main:**
  `docs/qa/` has 0 entries — no run JSON exists yet.
- **GGUF store — `Documents/.Sovereign_GGUFs` via SAF, never storage
  root.** Canonical for ALL Sovereign Android apps (Glenn, 6 Dec 2026,
  re-confirmed 7 Dec). Atlas has zero on-device GGUF surface today.
- **Auto-merge order (Glenn, 7 Dec 2026 ~17:17 CST):** merge only after
  CI is verified green on the PR head AND the PR is MERGEABLE/CLEAN;
  mark drafts ready first; squash-merge; prune the branch only after
  confirming the merge, as a separate step, never chained; red stays
  open. Applies to handbook and knowledge-base draft PRs too. Merges
  run through `gh pr ready` + `gh pr merge --squash` — the raw REST
  merge/ready endpoints 404 on this token.
- **ADR-001..013 and DEC-020..024** in `docs/architecture/` are locked
  (package/workspace architecture, provider implementations, GIS
  activation, app host, offline purity, SQLDelight migrations,
  standalone SDK + consumer, release security, bundle ingestion,
  Meshtastic protocol/transport, SDK licensing boundary, Meshtastic
  independent compatibility). A new ADR is written when a decision
  locks; a locked ADR is not re-argued in a PR body.
- **Closeout decisions (6 Dec 2026)** in
  `docs/decisions/masterbook-closeout-2026-12-06.md` (QA D15, Geo D14,
  TS MCP D12, Godot D11, Federal D11, Flutter D1/C9, FFmpeg D2, GGUF
  canonical path).

## Active milestone — reconciliation queue

The 4 Dec 2026 adversarial audit found **67 findings: 3 blocker /
29 major / 35 minors**, plans P1–P30 (verdict NOT RECONCILED). The
milestone is: land the queue, with the laptop gates proving each
landing.

- **Merged:** P1 (#45), P2 (#32), P4 (#29), P5 (#36), P6 (#39),
  P8 (#35), P9 (#42), P10 (#46), P11 (#31), P13 (#34), P14 (#37),
  P15 (#38), P16 (#40), P17 (#43), P18 (#44), P19 (#48), P21 (#41),
  P22 (#33), P23 (#50), P24 Gradle half (#47), P25 Gradle half (#49),
  P29 (#30), P30 (#51). Plus handbook PRs #18–#27, #52–#56, #60.
- **Open, VM-doable when unblocked:** P3 (blocked on G4), P7 (blocked
  on G3), P12 (blocked on G1), P20 (blocked on G5 device verdict),
  P24/P25 workflow halves (workflow-scope — Glenn's browser route),
  P26 (code/evidence half), P27, P28.
- **Honest note:** these four files make the repo self-aware; the loop
  comes from running, not from the files. Self-healing, self-teaching,
  self-building and self-improving happen in reconciliation turns, CI
  runs, and laptop/device gates — the files only point at the live
  state those turns produce. Never cite a foundation file as proof a
  gate passed.

## Work Orders (build instructions, not authorization)

- **Reconciliation spec pack** — 11 specs on the VM side
  (`~/workspace/atlas-reconciliation/specs/`: P1, P3, P7, P12, P20,
  P24-workflow-half, P25-workflow-half, P26, P27, P28,
  issue-09-radio-verification). The on-repo copy lives in
  `docs/state/specs/` (on main since #58 merged 8 Dec; content describes `896dd7bd`, refresh owed).
- **REA auto-copy** — pass 2 done 7 Dec (top 12, ideas-only, 0 copied).
  Auto-copy is gated on the repo license: Atlas has no LICENSE file,
  so nothing copies until Glenn names one.
- **CI-gate drafts** — P24/P25 workflow halves (assemblePlayCandidate
  + zipalign + `.so` check). Applies via Glenn's browser route; this
  VM's token lacks `workflow` scope.
- **Splash device gate** — laptop Gradle gate + Moto G cold-start /
  rotation check for the merged Layer 1 (PR #59).

## Explicit non-goals

- No SDK/APK distribution until #16 is resolved. Release readiness
  is 0% while the licensing disposition is open.
- No on-device GGUF / Ollama scope. No local LLM, no model downloads.
- No Room / Hilt / WorkManager. Raw `SQLiteDatabase` for MBTiles,
  SQLDelight for the app DB, no WorkManager chains.
- No release-prep work (P3, 16 KB proof, minified release) until G4
  is decided. No glyph/sprite pipeline until G3 is decided. No KML
  style model until G1 is decided. No `addLayerBelow` migration until
  the G5 device verdict exists.
