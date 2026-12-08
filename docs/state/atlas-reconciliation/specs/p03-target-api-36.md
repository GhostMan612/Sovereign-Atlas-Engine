# Work order — P3: Target API 36 and CI platform android-36

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P3 — `fix(release): target API 36 and CI platform android-36`
- **Status:** SPEC ONLY. Two halves: (a) Gradle half — implementer builds on a laptop; (b) workflow
  half — **Glenn-applies** (this VM's token cannot touch `.github/workflows/*`; see Section 4).

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| D1 | **Blocker** | targetSdk/compileSdk 35: Play rejects new apps/updates below API 36 since 31 Aug 2026 |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- `apps/atlas-android/app/build.gradle:29`: `compileSdk = 35`
- `apps/atlas-android/app/build.gradle:39`: `targetSdk = 35`
- `apps/atlas-android/app/build.gradle:31–34,40–41`: version defaults `versionName "1.0"` /
  `versionCode 1` (context only — versioning itself is P25, not this plan).
- `.github/workflows/atlas-ci-safe.yml:26` (job `verify`): 
  `packages: 'platform-tools platforms;android-35 build-tools;35.0.0'`
- `.github/workflows/atlas-ci-safe.yml:88` (job `sdk-consumer-maven`):
  `packages: 'platform-tools platforms;android-35 build-tools;35.0.0'`
- No `android-36` anywhere in the repo (grep-verified 6 Dec 2026).
- `apps/atlas-android/app/src/test/java/com/sovereignatlas/atlas/android/ReleasePipelineContractTest.kt`
  currently contains **no** assertion on `targetSdk`/`compileSdk` (grep for `targetSdk|compileSdk|35|36`
  returns nothing in that file) — the extension required by the acceptance criteria does not exist yet.
- The same contract test **does** assert the workflow must NOT contain `:app:assemblePlayRelease` or
  `:app:assembleEnterpriseRelease` (`ReleasePipelineContractTest.kt:50–51`). P3 must not weaken
  those assertions, and must not add any release-assemble step to the workflow.
- Context: AGP `8.13.2` (`apps/atlas-android/build.gradle:13`), Gradle `8.13`
  (`apps/atlas-android/gradle/wrapper/gradle-wrapper.properties:4`), MapLibre
  `org.maplibre.gl:android-sdk:13.3.1` (`app/build.gradle:154`).

### Drift / corrections vs the audit

- **None on the finding itself.** All cited lines match `ec1b005` exactly.
- Clarification: the audit's "CI platform android-36" means **both** SDK-install steps
  (`atlas-ci-safe.yml:26` and `:88`) — the second one is easy to miss because it lives in the
  `sdk-consumer-maven` job, not the `verify` job.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P3)

> `app/build.gradle` (35→36), `atlas-ci-safe.yml` (both SDK-install steps). Acceptance: CI green on
> the new platform; `targetSdk`/`compileSdk` asserted 36 by extending `ReleasePipelineContractTest`;
> no API 36 behavior regressions. **Glenn-applies (workflow part).** Sequenced per decision G4.

## 3. Decision needed — G4 (release-prep timing)

**Question for Glenn:** API 36 + 16 KB + R8 work is release-gating, but release is NO-GO on
licensing #16 regardless. Do it now, or defer to release prep and keep the audit's release
findings parked? (G4 also sequences P24.)

**What is blocked on G4:** the *timing* of this PR, not its content. The change itself is fully
specified below.

**What can be done before G4 lands:**

- Everything in the Gradle half can be prepared as a draft PR (bump + contract-test extension +
  laptop gate run) and held unmerged until Glenn calls the timing.
- The workflow half can be prepared as an exact patch text (Section 5, step 4) for Glenn to apply
  — it cannot be applied from this VM under any circumstances.
- Do **not** merge or mark ready for review before G4 lands.

## 4. Constraints

- **Workflow half is Glenn-applies.** This VM's GitHub token 404s on `.github/workflows/*`
  (verified 30 Nov 2026: tree creation 404s on those entries while identical calls succeed for
  other paths). Workflow edits need Glenn's browser or a token with workflow scope. The spec
  therefore gives Glenn exact patch text; the implementer must NOT attempt to push workflow
  changes from this VM, and must NOT fold the workflow change into a Gradle-only PR and call
  the plan done.
- **No Java/Android SDK on this VM** — the Gradle half must be built and gated on Glenn's laptop.
  Do not attempt any Gradle build here.
- **Release hold:** main is frozen by ruleset 27326190 ("Release hold - freeze main"). Open a
  **draft PR**; Glenn is sole merge authority.
- **Do not weaken the release guard.** The fail-closed signing guard
  (`app/build.gradle:107–108`, name-based `contains("release")`) and the contract test's
  no-`assemble*Release` assertions stay intact. API 36 changes nothing about signing.
- **Meshtastic licensing (#16)** remains the distribution blocker and is out of scope.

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

**API 36 extra gate step (laptop, after the bump):** install API 36 locally
(`sdkmanager "platforms;android-36" "build-tools;36.0.0"`) and run the full gate command above
against the new platform. If the laptop SDK cannot install API 36, report that as a blocker —
do not claim the bump verified.

## 5. Implementation checklist

### Gradle half (implementer, laptop)

1. [ ] In `apps/atlas-android/app/build.gradle`: `compileSdk = 35` → `36` (line 29),
      `targetSdk = 35` → `36` (line 39). Nothing else in that file changes in this plan.
2. [ ] Extend `ReleasePipelineContractTest.kt` with assertions that `targetSdk` and `compileSdk`
      are 36. Suggested shape (follow the file's existing pattern of reading repo files and
      asserting on their text): read `app/build.gradle` and assert it contains
      `compileSdk = 36` and `targetSdk = 36`, and assert it does **not** contain `= 35` for
      either. Do not hardcode the assertion to a line number.
3. [ ] Run the full laptop host gate (Section 4). All suites green.
4. [ ] Check API 36 behavior changes against the app's actual surface and record the result in
      the PR body (even if the result is "no impact found"):
      - Edge-to-edge: the app targets API 35 already, so edge-to-edge enforcement is not new at
        36, but verify no layout regression in the map/splash screens.
      - Back navigation: predictive-back behavior — verify the back stack still behaves.
      - 16 KB page size: note that D3 (P24) is the plan that proves it; P3 does **not** prove
        16 KB support. Say so explicitly in the PR body so nobody reads P3 as closing D3.
      - MapLibre 13.3.1 on API 36: run the app on an API 36 emulator/device if one is available;
        if none is available, say so — do not claim device verification that did not happen.
5. [ ] Open a **draft PR** titled `fix(release): target API 36 and CI platform android-36`
      referencing finding D1 and decision G4. State in the PR body that the workflow half is
      Glenn-applies and give the exact patch below.

### Workflow half (Glenn-applies — exact patch text)

6. [ ] Glenn (browser, or a token with workflow scope) applies this exact change to
      `.github/workflows/atlas-ci-safe.yml` — **both** occurrences, lines 26 and 88:

```diff
-          packages: 'platform-tools platforms;android-35 build-tools;35.0.0'
+          packages: 'platform-tools platforms;android-36 build-tools;36.0.0'
```

      Do not change anything else in the workflow in this step. In particular: do not add an
      `assemble*Release` step (the contract test forbids it), do not change triggers, permissions,
      or action pins.
7. [ ] After the workflow patch, CI must run on the PR (push triggers `verify` + `sdk-consumer-maven`).
      Confirm both jobs green on the new platform.

## 6. What "done" looks like

- `compileSdk = 36` and `targetSdk = 36` in `app/build.gradle`; no `35` remains for either.
- Both SDK-install steps in `atlas-ci-safe.yml` install `platforms;android-36` +
  `build-tools;36.0.0`.
- `ReleasePipelineContractTest` asserts 36 for both values and passes.
- Full laptop host gate green; CI green on the draft PR on the new platform.
- PR body records the API 36 behavior-change check (Section 5, step 4) honestly, including any
  device/emulator verification that could **not** be done.
- Draft PR open, unmerged (merge is Glenn's call; main is frozen; G4 timing respected).
