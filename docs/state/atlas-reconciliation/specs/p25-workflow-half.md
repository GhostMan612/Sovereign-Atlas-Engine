# Work order — P25 (workflow half only): Remove CI's hardcoded 1.1.0 literals

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P25 — `fix(release): single source of truth for versions`
- **Status:** SPEC ONLY — **WORKFLOW HALF ONLY.** The Gradle/catalog half (single version source,
  contract test, validation) is being built separately — spec ONLY the workflow half here,
  referencing the companion PR (companion Gradle-half PR (P25) — PR number unknown yet).
  Do not implement the Gradle/catalog half in this spec's PR.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| D4 | **Major** | Versioning has no single source of truth; a release could ship as 1.0/1 |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

Four independent version literals (audit's count, re-confirmed):

1. **App defaults** — `apps/atlas-android/app/build.gradle:31–34,40–41`:
   `resolvedVersionName = … : "1.0"`, `resolvedVersionCode = … : 1`, overridable only by
   `ATLAS_VERSION_NAME` / `ATLAS_VERSION_CODE`, which CI never sets.
2. **SDK hardcoded** — `apps/atlas-android/atlas-sdk/build.gradle:55`: `version = '1.1.0'`.
3. **Consumer default** — `samples/sdk-consumer/build.gradle:6`:
   `def atlasSdkVersion = providers.gradleProperty('atlasSdkVersion').getOrElse('1.1.0')`.
4. **CI hardcoded `1.1.0` in 8 places** — `.github/workflows/atlas-ci-safe.yml`, all confirmed
   by grep 6 Dec 2026:
   - `:99–102` — `ARTIFACT_DIR="$REPO_DIR/com/sovereignatlas/atlas-sdk/1.1.0"` and the three
     `test -f "$ARTIFACT_DIR/atlas-sdk-1.1.0.{jar,pom,module}"` assertions.
   - `:116–118` — the three negative-fixture `rm -f …/1.1.0/*.jar*|*.pom*|*.module*` lines.
   - `:153` — `grep -q "com.sovereignatlas:atlas-sdk:1.1.0" runtime-deps.txt`.

No validation anywhere: `resolvedVersionCode` calls `.toInteger()` with no range check, and nothing
enforces that `versionCode` ever increments — the same code could be shipped twice (audit).

### Scope boundary (read this first)

- **In scope for THIS spec (workflow half):** removing the 8 hardcoded `1.1.0` literals from
  `atlas-ci-safe.yml` (lines 99–102, 116–118, 153) so the workflow reads the version from the
  single source the companion PR creates.
- **Out of scope for THIS spec (companion Gradle-half PR (P25)):** the single version source
  itself (e.g. `gradle.properties` or a version catalog), consuming it in the app, SDK, and
  sample, the contract test asserting all four agree, and rejecting non-numeric/non-incrementing
  codes. **Do not implement any of those here.**
- **Hard dependency:** the workflow half cannot be written until the companion PR has fixed the
  *name and shape* of the single source (what property/file holds the version, and how a shell
  step reads it). If the companion PR is not yet merged, this spec's PR is a patch *against the
  companion PR's branch*, not against main — or it waits. Do not invent a property name and hope
  the companion PR matches it.

### Drift / corrections vs the audit

- **None on the finding itself.** All 8 CI literals match the cited lines exactly at `ec1b005`.
- Clarification: the audit's plan-table line range "atlas-ci-safe.yml:99-102,116-118,153" is exact;
  the 8 literals are 4 + 3 + 1 as listed above.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P25)

> Version in one place (`gradle.properties` or version catalog), consumed by app, SDK, sample, and
> CI; contract test asserting all four agree; reject non-numeric/non-incrementing codes.
> Acceptance: bumping one value flows everywhere; CI's hardcoded `1.1.0` literals gone.
> **Glenn-applies (workflow part).**

**Workflow-half acceptance (this spec's share):** zero hardcoded `1.1.0` literals remain in
`atlas-ci-safe.yml` (grep-clean); the workflow derives the version from the companion PR's single
source; the `sdk-consumer-maven` job still passes (publish → verify → negative checks → runtime
deps check) with the derived version.

## 3. Decision needed

**None.** P25 has no G-decision attached. The only gating item is the companion PR: the workflow
half needs the single source to exist and its read-out shape to be fixed before the workflow can
reference it.

**What is blocked on the companion PR:** everything in the workflow half — the exact replacement
text for each of the 8 literals depends on how the version is exposed (Gradle property? a file?
an environment variable set by a Gradle task?). Do not write the workflow patch until the
companion PR's interface is known.

**What can be done before the companion PR lands:**

- List the 8 literals and what each one *does* (Section 1, item 4) so the replacement is mechanical
  once the source shape is known.
- Draft the replacement pattern for the most likely shapes (Gradle property read via a tiny
  `./gradlew -q printVersion`-style task, or a `gradle.properties` read in shell) — as a draft,
  clearly marked "pending companion PR's interface".
- Verify the current `sdk-consumer-maven` job passes on main (CI green) so there is a known-good
  baseline to compare against after the change.

## 4. Constraints

- **Workflow half is Glenn-applies.** This VM's GitHub token 404s on `.github/workflows/*`
  (verified 30 Nov 2026). Workflow edits need Glenn's browser or a token with workflow scope.
  The spec therefore gives Glenn exact patch text once the companion PR fixes the interface; the
  implementer must NOT attempt to push workflow changes from this VM.
- **No Java/Android SDK on this VM** — do not attempt any Gradle build here. The companion PR's
  Gradle half is gated on Glenn's laptop; the workflow half is verified by CI.
- **Do not break the negative checks.** Lines 116–118 and 153 are not cosmetic: they are the
  missing-jar / missing-metadata / missing-artifact negative assertions of the isolated Maven
  consumer test. The version must be substituted into those paths, not deleted with the literal.
  Deleting a negative check to make the literal disappear is a regression, and the PR must not do it.
- **Do not hardcode a new literal.** Replacing `1.1.0` with another literal (e.g. `1.2.0`) is not
  the fix — the version must be *derived* from the single source on every run.
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority.

### Laptop host gate (exact commands — from `~/workspace/custom-skills/android_gradle_host_gate/SKILL.md`)

The workflow half has no Gradle code of its own, so the laptop gate applies to the companion PR,
not this one. It is recorded here because the workflow change must be validated against a
known-good local run before CI is trusted:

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

## 5. Implementation checklist

### Pre-work (implementer — no workflow change yet)

1. [ ] Confirm the companion Gradle-half PR (P25) has fixed the single source's name and shape
      (property/file/task that exposes the version to shell). If it has not, stop — do not write
      the workflow patch.
2. [ ] On the laptop, verify the version can be read from the single source in a shell one-liner
      (the exact command the workflow will use). Record it.

### Workflow half (Glenn-applies — exact patch text, to be finalized once step 1 lands)

3. [ ] Glenn (browser, or a token with workflow scope) replaces the 8 literals in
      `.github/workflows/atlas-ci-safe.yml`, in the `sdk-consumer-maven` job, deriving the version
      from the companion PR's single source. Target shape (finalize the read-out command per
      step 2; do **not** apply with a guessed command):

```diff
 # :99-102 — publish verification: derive VERSION from the single source, then:
-          ARTIFACT_DIR="$REPO_DIR/com/sovereignatlas/atlas-sdk/1.1.0"
-          test -f "$ARTIFACT_DIR/atlas-sdk-1.1.0.jar"
-          test -f "$ARTIFACT_DIR/atlas-sdk-1.1.0.pom"
-          test -f "$ARTIFACT_DIR/atlas-sdk-1.1.0.module"
+          ARTIFACT_DIR="$REPO_DIR/com/sovereignatlas/atlas-sdk/$VERSION"
+          test -f "$ARTIFACT_DIR/atlas-sdk-$VERSION.jar"
+          test -f "$ARTIFACT_DIR/atlas-sdk-$VERSION.pom"
+          test -f "$ARTIFACT_DIR/atlas-sdk-$VERSION.module"
 # :116-118 — negative fixtures: same substitution, paths unchanged otherwise
-          rm -f "$NO_JAR_REPO"/com/sovereignatlas/atlas-sdk/1.1.0/*.jar*
-          rm -f "$NO_META_REPO"/com/sovereignatlas/atlas-sdk/1.1.0/*.pom*
-          rm -f "$NO_META_REPO"/com/sovereignatlas/atlas-sdk/1.1.0/*.module*
+          rm -f "$NO_JAR_REPO"/com/sovereignatlas/atlas-sdk/$VERSION/*.jar*
+          rm -f "$NO_META_REPO"/com/sovereignatlas/atlas-sdk/$VERSION/*.pom*
+          rm -f "$NO_META_REPO"/com/sovereignatlas/atlas-sdk/$VERSION/*.module*
 # :153 — runtime deps assertion: same substitution
-          grep -q "com.sovereignatlas:atlas-sdk:1.1.0" runtime-deps.txt
+          grep -q "com.sovereignatlas:atlas-sdk:$VERSION" runtime-deps.txt
```

      Rules for the final patch: the version is read **once** (one step at the top of the job,
      or one variable assignment) and reused as `$VERSION` in all 8 places; no literal version
      remains anywhere in the file; the negative checks keep their exact semantics with the
      substituted path.
4. [ ] After Glenn applies the patch, CI runs on the PR. Confirm the `sdk-consumer-maven` job is
      green — including the negative checks (they must still *fail cleanly* on the broken
      fixtures, per the job's `assert_resolution_fails` logic) and the `grep -q` runtime-deps
      assertion.

## 6. What "done" looks like

- `grep -n "1\.1\.0" .github/workflows/atlas-ci-safe.yml` returns nothing.
- The `sdk-consumer-maven` job is green with the version derived from the single source
  (prove it by bumping the single source in the companion PR and watching CI pick it up — or,
  if the bump test is not run, state that in the PR body).
- The companion Gradle-half PR (P25) is also green; together the two PRs satisfy the full P25
  acceptance ("bumping one value flows everywhere").
- Draft PR open, unmerged (merge is Glenn's call; main is frozen).
