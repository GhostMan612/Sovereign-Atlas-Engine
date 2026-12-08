# Work order — P26: Resolve release runtime graphs and publish distribution evidence

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P26 — `ci(release): resolve release runtime graphs and publish distribution evidence`
- **Status:** SPEC ONLY. Fully Glenn-applies (workflow). Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| D5 | **Major** | Release runtime graphs are never resolved in CI; the real distribution gate never runs in CI |
| D7 | **Major** | CI produces and retains zero release evidence |
| D9 | **Major** | Checked-in dependency inventories are stale and already disagree with the licensing audit |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- `.github/workflows/atlas-ci-safe.yml:54–56` ("Test distribution hold" step): runs only
  `./gradlew atlasDistributionGateTest --console=plain` — a synthetic-evidence self-test.
- `apps/atlas-android/distribution-gate.gradle:107`: `tasks.register('atlasDistributionInventory')`
  — read-only, generates the three inventories. **Never invoked in CI** (grep-verified: no
  `atlasDistributionInventory` in the workflow).
- `apps/atlas-android/distribution-gate.gradle:101–104` (`productionInventories`): resolves
  `sdk: runtimeClasspath`, `play: playReleaseRuntimeClasspath`,
  `enterprise: enterpriseReleaseRuntimeClasspath`, writing to
  `layout.buildDirectory.dir('reports/distribution')` — i.e. the task **does** resolve the
  release graphs. The gap is purely that CI never runs it.
- `apps/atlas-android/distribution-gate.gradle:167`: `tasks.register('atlasDistributionGate')`;
  `:171`: `tasks.register('atlasSdkDistributionGate')`.
  - **Drift note:** the audit cites the three tasks at `:107,167,175`. The third task is actually
    at **:171**, not :175. Line 175 is inside the `gradle.taskGraph.whenReady` block that follows.
- `apps/atlas-android/distribution-gate-tests.gradle:234–235`: the gate *test's* inventory section
  resolves only SDK `runtimeClasspath` / `testRuntimeClasspath` — the audit's D5 claim about the
  test is accurate, and it is exactly why the CI step must run the real `atlasDistributionInventory`
  task (which covers the release graphs) rather than extending the synthetic test.
- `.github/workflows/atlas-ci-safe.yml:57–75,166–172`: the workflow uploads only unit-test reports,
  both with `retention-days: 7`. No `gate.json`, no distribution inventories ever leave a CI run.
- Checked-in inventories `docs/atlas-production/evidence/dependency-inventories/{sdk,play,enterprise}.json`
  (re-counted 6 Dec 2026 — audit's numbers confirmed exactly): **sdk 7 artifacts / 27 deps;
  play and enterprise 149 artifacts / 957 deps each**. Last touched in `6b92bfa`
  (`git log -1` confirmed: "Implement licensing and cloud boundaries; host tests pass").
  The licensing audit at `ea9f03d` records 14 SDK artifacts and 192 Maven artifacts per app flavor —
  the checked-in files already disagree with it.
- `DISTRIBUTION_GATE.md:5` itself says the snapshots are "historical evidence, not authorization"
  and "must be regenerated for the exact candidate" — but nothing regenerates or diffs them.

### Why the real gate stays out of CI (do not "fix" this)

The real `atlasDistributionGate` is correctly fail-closed by design: it always blocks without
external trust env vars (`ATLAS_REVIEWER_ID`, `ATLAS_REVIEWER_PUBLIC_KEY`, `ATLAS_EVIDENCE_DIR`,
`ATLAS_SOURCE_ARCHIVE` — see `distribution-gate.gradle:139–144`). Running it in CI would fail
every run by design. P26 adds the **read-only inventory task** to CI and asserts it succeeds; it
must **not** add the real gate to CI, and it must not add fake trust env vars to make the gate pass.

### Drift / corrections vs the audit

- **Line drift (minor):** `atlasSdkDistributionGate` is at `distribution-gate.gradle:171`, not
  `:175` as cited in D5. The other two task lines (`:107`, `:167`) are exact.
- **No drift** on D5/D7/D9 substance. Inventory counts re-verified exactly.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P26)

> CI step running `atlasDistributionInventory` (read-only) and uploading
> `build/reports/distribution/` (7-day retention); regenerate and commit the checked-in inventories
> with the generating commit recorded. Acceptance: CI resolves
> `playReleaseRuntimeClasspath`/`enterpriseReleaseRuntimeClasspath` green; uploaded inventories
> match the checked-in ones. **Glenn-applies.**

## 3. Decision needed

**None.** P26 has no G-decision attached. It is pure CI + evidence-regeneration work.

**What can be done before the workflow patch lands (i.e. now, on the laptop):**

- Run `./gradlew atlasDistributionInventory` on the laptop and confirm it succeeds on
  `ec1b005` — this proves the step CI will run is green before CI ever runs it. If it fails on
  the laptop, that failure is P26's first finding, not a CI problem.
- Regenerate the three checked-in inventories with that task and diff them against the committed
  ones — the diff *is* the D9 evidence. Do not commit the regeneration until the workflow step
  exists to keep it fresh (or commit it as part of the same PR — see Section 5, step 2).

## 4. Constraints

- **Fully Glenn-applies (workflow).** This VM's GitHub token 404s on `.github/workflows/*`
  (verified 30 Nov 2026). The workflow step and the artifact-upload block need Glenn's browser or
  a token with workflow scope. The spec gives Glenn exact patch text; the implementer must NOT
  attempt to push workflow changes from this VM.
- **No Java/Android SDK on this VM** — the laptop runs `atlasDistributionInventory` and the
  regeneration. Do not attempt any Gradle build here.
- **Read-only inventory task only.** The CI step runs `atlasDistributionInventory`, never
  `atlasDistributionGate` / `atlasSdkDistributionGate` (fail-closed by design — see Section 1).
  Do not add trust env vars to CI to make the gate pass.
- **Retention:** 7-day retention for the uploaded `build/reports/distribution/` artifact is fine
  for dev evidence (matches the existing test-report uploads). A real release manifest needs
  90 days — that is a release-pipeline design decision, explicitly **not** this plan's (per D7).
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority. The regenerated inventories are committed in that PR (or a companion commit in the
  same PR) — they are not pushed directly to main.
- **Meshtastic licensing (#16)** remains the distribution blocker and is out of scope; the
  inventories are evidence, not authorization (`DISTRIBUTION_GATE.md:5`).

### Laptop host gate (exact commands — from `~/workspace/custom-skills/android_gradle_host_gate/SKILL.md`)

The skill prescribes the shape, not literal paths — Glenn's laptop paths must be confirmed on the
machine before running. Per the skill:

1. In **every new PowerShell terminal**, set `JAVA_HOME` and `ANDROID_HOME` first — the values do
   not carry to a new terminal.
2. **Check that `JAVA_HOME` points at a path that exists on the laptop before running the gate** —
   a stale Studio path fails the gate before any code runs.
3. Treat `SDK location not found` as a terminal setup failure first; re-check the per-terminal
   values before changing code.
4. Run `.\gradlew.bat` **from the project folder** (`apps/atlas-android`) in PowerShell.
5. Do not call a gate green until the unit tests have actually run — a lint failure stops Gradle
   before the tests start.

Exact gate command (mirrors CI, `.github/workflows/atlas-ci-safe.yml:41–51`, Windows form):

```powershell
cd apps/atlas-android
.\gradlew.bat :atlas-sdk:test :sdk-consumer:test :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest --console=plain --continue --stacktrace --rerun-tasks --no-build-cache
```

**P26 laptop pre-proof (before the workflow patch):**

```powershell
cd apps/atlas-android
.\gradlew.bat atlasDistributionInventory --console=plain --stacktrace
```

Then inspect `build/reports/distribution/` — expect `sdk.json`, `play.json`, `enterprise.json`
(and confirm the play/enterprise inventories resolve the release runtime graphs, not the debug ones).

## 5. Implementation checklist

### Pre-work (implementer, laptop — no workflow change yet)

1. [ ] Laptop pre-proof: run `atlasDistributionInventory` (Section 4) on `ec1b005`. Confirm it
      succeeds and produces `sdk.json` / `play.json` / `enterprise.json` under
      `apps/atlas-android/build/reports/distribution/`.
2. [ ] Regenerate the checked-in inventories: copy the three fresh files over
      `docs/atlas-production/evidence/dependency-inventories/{sdk,play,enterprise}.json`.
      Diff against the committed versions and record the scale of the drift (artifact counts
      before/after — the audit expects roughly sdk 7→14 artifacts, play/enterprise 149→192
      Maven artifacts per the `ea9f03d` licensing audit; record the actual numbers, do not assume
      them). **Record the generating commit** (the HEAD the inventories were generated from) —
      e.g. in the PR body and, if the repo has a convention for it, in the inventory files'
      neighbouring docs. Do not commit the regeneration yet — it goes in the PR with the workflow
      step (step 4), so the two land together and the "uploaded matches checked-in" acceptance
      can be verified on the first CI run.
3. [ ] If `atlasDistributionInventory` fails on the laptop, stop and report the failure with the
      exact Gradle error — that is a P26 finding (release-graph resolution breakage), and the
      workflow step must not be written to paper over it.

### Workflow half (Glenn-applies — exact patch text)

4. [ ] Glenn (browser, or a token with workflow scope) adds to the `verify` job in
      `.github/workflows/atlas-ci-safe.yml`, after the "Test distribution hold" step (`:54–56`):

```yaml
      - name: Resolve release runtime graphs (read-only inventory)
        working-directory: apps/atlas-android
        run: ./gradlew atlasDistributionInventory --console=plain
      - name: Upload distribution inventories
        if: always()
        uses: actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02
        with:
          name: ci-distribution-inventories
          if-no-files-found: error
          retention-days: 7
          path: apps/atlas-android/build/reports/distribution/
```

      Notes on the patch text:
      - The `upload-artifact` action SHA above is copied from the existing upload step
        (`atlas-ci-safe.yml:59`) — verify it is still the pinned version in the file at apply
        time; do not introduce an unpinned or differently-pinned action.
      - The step runs `./gradlew atlasDistributionInventory` only — never `atlasDistributionGate`.
      - `if: always()` on the upload mirrors the existing test-report upload, so the inventories
        are retained even if a later step fails. `if-no-files-found: error` mirrors the existing
        uploads: a run that produces no inventories fails loudly instead of silently uploading
        nothing.
5. [ ] Commit the regenerated inventories from step 2 in the same PR as the workflow change (or
      as a second commit in the same PR), with the generating commit recorded in the PR body.
6. [ ] After Glenn applies the patch, CI runs on the PR. Confirm: the new inventory step is
      green (release graphs resolve), the upload succeeds, and the **uploaded inventories match
      the checked-in ones** — download the `ci-distribution-inventories` artifact from that run
      and diff it against the committed files. Any mismatch is a failure of the acceptance
      criteria, not a rounding error.

## 6. What "done" looks like

- CI resolves `playReleaseRuntimeClasspath` / `enterpriseReleaseRuntimeClasspath` green on every
  run (the inventory step passes).
- `build/reports/distribution/` is uploaded as `ci-distribution-inventories` (7-day retention) on
  every run.
- The checked-in inventories are regenerated, committed, and **byte-identical (modulo ordering
  the generator itself controls) to the uploaded ones from the same commit** — verified by the
  diff in step 6.
- The real distribution gate still runs nowhere in CI (fail-closed preserved); no trust env vars
  added to CI.
- Unit suites still green (`verify` job).
- Draft PR open, unmerged (merge is Glenn's call; main is frozen).
