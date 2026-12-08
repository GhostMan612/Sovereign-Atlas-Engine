# Work order — P24 (workflow half only): CI job building unsigned :app:assemblePlayCandidate + zipalign / .so alignment verification

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P24 — `feat(release): R8 minified release build type + 16 KB alignment proof`
- **Status:** SPEC ONLY — **WORKFLOW HALF ONLY.** The Gradle half is being built as a separate draft
  PR by another agent (companion Gradle-half PR (P24) — PR number unknown yet). This spec covers
  **only** the workflow half and must not duplicate or conflict with the Gradle half.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| D2 | **Major** | CI is debug-only; no minified/R8 release is ever built |
| D3 | **Major** | 16 KB page-size alignment: no NDK, no flag, no check anywhere |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- `.github/workflows/atlas-ci-safe.yml` contains **zero** `assemble`/`bundle` invocations
  (grep-verified 6 Dec 2026). It runs only unit tests (`:41–51`:
  `:atlas-sdk:test :sdk-consumer:test :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest`),
  A4 Python tests, `atlasDistributionGateTest` (`:54–56`), and the isolated Maven consumer.
- `apps/atlas-android/app/build.gradle:92–95`: the `release` build type is just
  `if (hasReleaseSigning) { signingConfig signingConfigs.release }` — **no `minifyEnabled`, no
  `shrinkResources`, no R8/ProGuard rules file anywhere in `apps/`** (audit grep-verified; the
  release block was re-read 6 Dec 2026 and confirms it).
- `apps/atlas-android/app/build.gradle:97–100`: the `candidate` build type exists —
  `initWith release`, `signingConfig null`, `matchingFallbacks = ['release']`. This is the
  unsigned release-equivalent variant the CI job must build (see Section 5).
- `apps/atlas-android/app/build.gradle:107–108`: the fail-closed signing guard is name-based —
  `taskGraph.allTasks.any { it.name.toLowerCase().contains("release") }`. Note: a task named
  `assemblePlayCandidate` does **not** contain "release", so the guard does not fire for it —
  which is exactly why the candidate variant is buildable unsigned in CI. Do not "fix" the guard
  in this plan (that is D10, plan P30).
- No `ndkVersion`, no `packagingOptions`/`jniLibs`, no `-Wl,-z,max-page-size=16384` in any Gradle
  file or `gradle.properties` (audit grep-verified). No `zipalign -c -P 16` or `readelf` page-size
  check in CI (grep-verified 6 Dec 2026).
- The only native code comes prebuilt inside the MapLibre AAR
  (`org.maplibre.gl:android-sdk:13.3.1`, `app/build.gradle:154`) — whose `.so` alignment this repo
  never verifies.
- **Contract-test guard (critical):** `ReleasePipelineContractTest.kt:50–51` asserts the workflow
  must NOT contain `:app:assemblePlayRelease` or `:app:assembleEnterpriseRelease`. The new CI job
  must build **`:app:assemblePlayCandidate`** — never a `*Release` variant — or the contract test
  fails and the release guard is bypassed in CI.
- Google's page-size guidance (audit-verified): apps targeting API 35+ must support 16 KB pages;
  **from 1 Feb 2027 updates that don't support it cannot be released**. D1 (P3) and D3 compound.

### Scope boundary (read this first)

- **In scope for THIS spec (workflow half):** a new CI job (or step) that builds unsigned
  `:app:assemblePlayCandidate`, then runs `zipalign -c -P 16` and a `.so` alignment verification
  on the produced APK/AAB, and records the result.
- **Out of scope for THIS spec (companion Gradle-half PR (P24)):** `minifyEnabled true` +
  `shrinkResources true` + `proguardFiles` in the `release` build type; `app/proguard-rules.pro`
  (keep MapLibre/SQLDelight/Wire rules); pinning `ndkVersion` (r28+). **Do not implement any of
  those here.** If the workflow half lands before the Gradle half, the CI job will build an
  un-minified candidate — that is expected and must be recorded as such in the PR body; the
  zipalign/`.so` checks are still meaningful on the un-minified artifact, and the minification
  proof arrives with the companion PR.
- **Sequencing:** the two halves may land in either order, but neither half alone closes P24.
  The PR body of whichever lands second must state that P24 is complete only when both are green.

### Drift / corrections vs the audit

- **None on the finding itself.** All cited lines match `ec1b005` exactly.
- Clarification: the audit plan table says "add a CI job building unsigned `:app:assemblePlayCandidate`
  plus `zipalign -c -P 16` and `.so` alignment verification" — this spec pins that to the
  `candidate` build type (`app/build.gradle:97–100`) specifically because the contract test
  forbids `assemble*Release` in the workflow. Building `:app:assemblePlayRelease` unsigned in CI
  is not an option.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P24)

> Add `minifyEnabled true`, `shrinkResources true`, `proguardFiles` to `release` in
> `app/build.gradle`; add `app/proguard-rules.pro` (keep MapLibre/SQLDelight/Wire rules); pin
> `ndkVersion` (r28+); add CI job building unsigned `:app:assemblePlayCandidate` plus
> `zipalign -c -P 16` and `.so` alignment verification. Acceptance: CI builds a shrunk
> release-equivalent APK/AAB; zipalign check passes; unit suites still green.
> **Glenn-applies (workflow part).**

**Workflow-half acceptance (this spec's share of the above):** the CI job builds unsigned
`:app:assemblePlayCandidate`; `zipalign -c -P 16` passes on the produced artifact; the `.so`
alignment check passes (or fails loudly with the offending library named); unit suites still green.
The "shrunk" half of the acceptance belongs to the companion Gradle-half PR (P24).

## 3. Decision needed — G4 (release-prep timing)

**Question for Glenn:** API 36 + 16 KB + R8 work is release-gating, but release is NO-GO on
licensing #16 regardless. Do it now, or defer to release prep and keep the audit's release
findings parked? (G4 also sequences P3.)

**What is blocked on G4:** the *timing* of this PR, not its content. The workflow half can be
prepared as exact patch text and held.

**What can be done before G4 lands:** draft the exact workflow patch (Section 5) and the
verification commands; confirm the `candidate` variant builds unsigned on the laptop (proves the
job's core command works before CI ever runs it). Do not apply the workflow change or open the PR
before G4.

## 4. Constraints

- **Workflow half is Glenn-applies.** This VM's GitHub token 404s on `.github/workflows/*`
  (verified 30 Nov 2026: tree creation 404s on those entries while identical calls succeed for
  other paths). Workflow edits need Glenn's browser or a token with workflow scope. The spec
  therefore gives Glenn exact patch text; the implementer must NOT attempt to push workflow
  changes from this VM.
- **No Java/Android SDK on this VM** — the laptop proves the `:app:assemblePlayCandidate` command
  and the zipalign/`.so` checks locally first. Do not attempt any Gradle build here.
- **Never build a `*Release` variant in CI.** The contract test forbids `assemblePlayRelease` /
  `assembleEnterpriseRelease` in the workflow, and the fail-closed signing guard exists to stop
  unsigned release artifacts. The job builds `assemblePlayCandidate` only.
- **Candidate APKs must never be distributed** (D10, plan P30; ADR-012). The CI job must not
  upload the candidate APK as a downloadable artifact, and must not publish it anywhere. The
  zipalign/`.so` evidence (logs, pass/fail) is the artifact — not the APK. If the job uploads
  anything, it uploads the check logs only.
- **16 KB deadline is real:** from 1 Feb 2027, updates without 16 KB support cannot be released.
  If the `.so` check fails (MapLibre 13.3.1's prebuilt `.so` is misaligned), that is a finding to
  report, not something to paper over — the PR must name the offending library.
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority.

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

**P24 laptop pre-proof (before the workflow patch is applied):**

```powershell
cd apps/atlas-android
.\gradlew.bat :app:assemblePlayCandidate --console=plain --stacktrace
```

Then, on the produced APK (under `app/build/outputs/apk/play/candidate/`), run the same checks
the CI job will run: `zipalign -c -P 16 <apk>` (must exit 0) and the `.so` alignment check
(e.g. `unzip -l` + `readelf -l` on each `.so`, verifying `LOAD` segment alignment `>= 16384` /
`2**14`). If `zipalign`/`readelf` are not on the laptop PATH, use the copies in the Android SDK
build-tools / NDK directories. Record the exact commands and their output in the PR body.

## 5. Implementation checklist

### Pre-work (implementer, laptop — no workflow change yet)

1. [ ] Confirm G4 is recorded for P24 timing. If not, stop after step 2.
2. [ ] Laptop pre-proof: run `:app:assemblePlayCandidate` (Section 4) on the current tree and
      confirm it builds unsigned with no credentials. Then run `zipalign -c -P 16` and the `.so`
      alignment check on the produced APK. Record pass/fail per check. If the `.so` check fails,
      name the offending library — do not adjust the check to pass.
3. [ ] Coordinate with the companion Gradle-half PR (P24): agree which PR lands first and what
      each PR body says about the other half. If the Gradle half lands first, the workflow job's
      first green run proves a *shrunk* artifact; if the workflow half lands first, the PR body
      must state the artifact is not yet shrunk and the minification proof is pending the
      companion PR.

### Workflow half (Glenn-applies — exact patch text)

4. [ ] Glenn (browser, or a token with workflow scope) adds a new job to
      `.github/workflows/atlas-ci-safe.yml` — suggested shape (adapt job name/placement to the
      file's existing style; the existing jobs are `verify` and `sdk-consumer-maven`, both
      `runs-on: ubuntu-latest`, `permissions: contents: read`):

```yaml
  release-candidate-proof:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    permissions:
      contents: read
    steps:
      - uses: actions/checkout@fbc6f3992d24b796d5a048ff273f7fcc4a7b6c09
        with:
          persist-credentials: false
      - uses: actions/setup-java@b6effb05e454b25005698d916606bdc6ffcbf961
        with:
          distribution: temurin
          java-version: 21
      - name: Setup Android SDK
        uses: android-actions/setup-android@be39fa834029ff78f1a44aa3bb0819b8fc2bd8fd
        with:
          packages: 'platform-tools platforms;android-35 build-tools;35.0.0'
      - name: Build unsigned release-equivalent candidate
        working-directory: apps/atlas-android
        run: |
          chmod +x ./gradlew
          ./gradlew :app:assemblePlayCandidate --console=plain --stacktrace
      - name: Verify 16 KB alignment (zipalign + .so check)
        working-directory: apps/atlas-android
        run: |
          APK=$(find app/build/outputs/apk/play/candidate -name '*.apk' | head -n 1)
          test -n "$APK"
          zipalign -c -P 16 "$APK"
          # .so alignment: every LOAD segment of every bundled .so must be 16 KB aligned.
          # (Exact script to be finalized by the implementer on the laptop pre-proof in step 2;
          # it must fail loudly naming the offending .so, never silently pass on an empty list.)
```

      Notes on the patch text:
      - The SDK `packages:` line must match whatever P3 has set at the time this lands (API 35
        today; API 36 if P3 lands first). Do not hardcode a stale platform.
      - The action SHAs above are copied from the existing workflow (`atlas-ci-safe.yml:16,19,23`)
        — verify they are still the pinned versions in the file at apply time; do not introduce
        unpinned or differently-pinned actions.
      - The `.so` check script is intentionally left as "finalize on laptop pre-proof": the
        implementer must supply the exact working script from step 2. **Do not apply the job with
        a placeholder `.so` check.** If the script is not ready, the job is not ready.
      - The job must **not** upload the APK. Upload check logs only, if anything.
5. [ ] After Glenn applies the patch, CI runs on the PR. Confirm the new job is green and the
      `verify` job (unit suites) is still green.

## 6. What "done" looks like

- The new CI job builds unsigned `:app:assemblePlayCandidate` green on every PR.
- `zipalign -c -P 16` passes on the produced APK; the `.so` alignment check passes (or fails
  loudly naming the library — a loud failure is a correct outcome of the check, not a reason to
  weaken it).
- Unit suites still green (`verify` job).
- No `assemble*Release` in the workflow (contract test still passes); no candidate APK uploaded
  or distributed.
- The PR body states which half this is, links the companion Gradle-half PR (P24), and states
  honestly whether the proven artifact is shrunk yet (depends on landing order).
- Draft PR open, unmerged (merge is Glenn's call; main is frozen; G4 timing respected).
